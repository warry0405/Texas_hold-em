package com.course.holdem.history;

import com.course.holdem.common.ApiException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

/** Read-only history for the authenticated participant; never exposes other players' cards. */
@Service
@Profile("formal")
public class HistoryService {
    private static final DateTimeFormatter UTC = DateTimeFormatter
            .ofPattern("uuuu-MM-dd'T'HH:mm:ss.SSS'Z'").withZone(ZoneOffset.UTC);
    private static final String MISSING_TURN = "00000000-0000-4000-8000-000000000000";

    private final HistoryMapper mapper;
    private final ObjectMapper json;

    public HistoryService(HistoryMapper mapper, ObjectMapper json) {
        this.mapper = mapper;
        this.json = json;
    }

    public Map<String, Object> matches(long userId, int page, int pageSize, String mode, Integer tableCapacity) {
        int safePage = Math.max(1, page);
        int safeSize = Math.min(100, Math.max(1, pageSize));
        int total = mapper.countMatches(userId, mode, tableCapacity);
        List<MatchRow> rows = mapper.listMatches(userId, mode, tableCapacity,
                safeSize, (safePage - 1) * safeSize);
        List<Map<String, Object>> items = rows.stream().map(row -> summary(row, userId)).toList();
        return map("items", items, "page", safePage, "pageSize", safeSize, "total", total);
    }

    public Map<String, Object> match(long userId, long matchId) {
        MatchRow row = mapper.findMatch(matchId, userId);
        if (row == null) {
            throw new ApiException(404, "RESOURCE_NOT_FOUND", "对局不存在或不属于你");
        }
        List<PlayerRow> players = mapper.listParticipants(matchId);
        List<Map<String, Object>> participants = players.stream().map(this::participant).toList();
        List<Map<String, Object>> hands = mapper.listHands(matchId).stream().map(this::handSummary).toList();
        return map("summary", summary(row, userId), "participants", participants, "hands", hands);
    }

    public Map<String, Object> hand(long userId, long handId) {
        HandRow row = mapper.findHand(handId, userId);
        if (row == null) {
            throw new ApiException(404, "RESOURCE_NOT_FOUND", "手牌不存在或不属于你");
        }
        Object result = null;
        if (row.getResultJson() != null) {
            try {
                result = json.readValue(row.getResultJson(), new TypeReference<Map<String, Object>>() { });
            } catch (Exception ignored) {
                result = null;
            }
        }
        List<Map<String, Object>> actions = mapper.listActions(handId).stream().map(this::action).toList();
        return map("summary", handSummary(row), "result", result, "actions", actions,
                "botDecisions", List.of());
    }

    private Map<String, Object> summary(MatchRow row, long userId) {
        List<PlayerRow> players = mapper.listParticipants(row.getId());
        Integer selfSeat = row.getSelfSeat();
        List<Map<String, Object>> opponents = new ArrayList<>();
        Integer finishRank = null;
        for (PlayerRow player : players) {
            if (selfSeat != null && player.getSeat() == selfSeat) {
                finishRank = player.getFinishRank();
            } else {
                opponents.add(participant(player));
            }
        }
        boolean active = "ACTIVE".equals(row.getStatus());
        return map("matchId", Long.toString(row.getId()), "mode", row.getMode(),
                "tableCapacity", row.getTableCapacity(), "status", row.getStatus(),
                "selfSeat", selfSeat == null ? 0 : selfSeat, "opponents", opponents,
                "winnerSeats", ints(row.getWinnerSeatsJson()),
                "pointsDelta", finishRank != null && finishRank == 1 ? 3 : 0,
                "startedAt", time(row.getStartedAt()),
                "endedAt", active ? null : time(row.getEndedAt()),
                "endReason", active ? null : row.getEndReason());
    }

    private Map<String, Object> participant(PlayerRow player) {
        return map("seat", player.getSeat(), "participantType", player.getParticipantType(),
                "userId", player.getUserId() == null ? null : Long.toString(player.getUserId()),
                "nickname", player.getDisplayNameSnapshot(),
                "avatarId", player.getAvatarSnapshot() == null ? "avatar-01" : player.getAvatarSnapshot());
    }

    private Map<String, Object> handSummary(HandRow hand) {
        return map("handId", Long.toString(hand.getId()), "handNo", hand.getHandNo(),
                "status", hand.getStatus(), "endReason", hand.getEndReason(),
                "startedAt", time(hand.getStartedAt()), "endedAt", time(hand.getEndedAt()));
    }

    private Map<String, Object> action(ActionRow action) {
        return map("seq", action.getSeq(), "seat", action.getSeat(), "street", action.getStreet(),
                "actionType", action.getActionType(), "raiseTo", action.getRaiseTo(),
                "chipsPaid", action.getChipsPaid(), "source", action.getSource(),
                "createdAt", time(action.getCreatedAt()),
                "turnId", action.getTurnId() == null ? MISSING_TURN : action.getTurnId());
    }

    private List<Integer> ints(String value) {
        if (value == null) {
            return List.of();
        }
        try {
            return json.readValue(value, new TypeReference<List<Integer>>() { });
        } catch (Exception ignored) {
            return List.of();
        }
    }

    private String time(LocalDateTime value) {
        return value == null ? null : UTC.format(value);
    }

    private static Map<String, Object> map(Object... pairs) {
        var result = new LinkedHashMap<String, Object>();
        for (int i = 0; i < pairs.length; i += 2) {
            result.put((String) pairs[i], pairs[i + 1]);
        }
        return result;
    }
}
