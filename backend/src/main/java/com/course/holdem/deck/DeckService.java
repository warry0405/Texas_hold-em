package com.course.holdem.deck;

import com.course.holdem.common.ApiException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** F07: system standard template is read-only; users manage up to 20 own templates. */
@Service
@Profile("formal")
public class DeckService {
    private static final int MAX_OWNED = 20;
    private static final Pattern CARD = Pattern.compile("[2-9TJQKA][cdhs]");
    private static final Set<String> FULL_DECK = fullDeck();

    private final DeckMapper mapper;
    private final ObjectMapper json;

    public DeckService(DeckMapper mapper, ObjectMapper json) {
        this.mapper = mapper;
        this.json = json;
    }

    public Map<String, Object> list(long userId, int page, int pageSize) {
        int safePage = Math.max(1, page);
        int safeSize = Math.min(100, Math.max(1, pageSize));
        List<DeckRow> rows = mapper.list(userId, safeSize, (safePage - 1) * safeSize);
        List<Map<String, Object>> items = rows.stream().map(this::summary).toList();
        return map("items", items, "page", safePage, "pageSize", safeSize, "total", mapper.count(userId));
    }

    public Map<String, Object> get(long userId, long deckId) {
        DeckRow row = requireVisible(userId, deckId);
        return detail(row);
    }

    @Transactional
    public Map<String, Object> create(long userId, DeckCreateRequest request) {
        String name = validateName(request.name());
        String description = validateDescription(request.description());
        List<String> cards = validateCards(request.cardOrder());
        if (mapper.countOwned(userId) >= MAX_OWNED) {
            throw new ApiException(409, "TEMPLATE_LIMIT", "每位用户最多保留20个牌组模板");
        }
        DeckRow row = new DeckRow();
        row.setOwnerUserId(userId);
        row.setName(name);
        row.setDescription(description);
        row.setCardOrderJson(writeCards(cards));
        row.setVersion(1);
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        row.setCreatedAt(now);
        row.setUpdatedAt(now);
        mapper.insert(row);
        return map("deckTemplateId", Long.toString(row.getId()), "version", 1);
    }

    @Transactional
    public Map<String, Object> update(long userId, long deckId, DeckUpdateRequest request) {
        DeckRow row = requireOwned(userId, deckId);
        String name = validateName(request.name());
        String description = validateDescription(request.description());
        List<String> cards = validateCards(request.cardOrder());
        if (row.getVersion() != request.expectedVersion()) {
            throw new ApiException(409, "VERSION_CONFLICT", "模板已被修改，请刷新后重试");
        }
        int updated = mapper.update(deckId, userId, name, description, writeCards(cards),
                request.expectedVersion(), LocalDateTime.now(ZoneOffset.UTC));
        if (updated == 0) {
            throw new ApiException(409, "VERSION_CONFLICT", "模板已被修改，请刷新后重试");
        }
        return map("deckTemplateId", Long.toString(deckId), "version", request.expectedVersion() + 1);
    }

    @Transactional
    public Map<String, Object> delete(long userId, long deckId) {
        requireOwned(userId, deckId);
        mapper.softDelete(deckId, userId, LocalDateTime.now(ZoneOffset.UTC));
        return map();
    }

    /** Visibility check used when creating a room. */
    public DeckRow requireVisible(long userId, long deckId) {
        DeckRow row = mapper.find(deckId);
        if (row == null || (row.getOwnerUserId() != null && !row.getOwnerUserId().equals(userId))) {
            throw new ApiException(404, "RESOURCE_NOT_FOUND", "牌组模板不存在");
        }
        return row;
    }

    private DeckRow requireOwned(long userId, long deckId) {
        DeckRow row = mapper.find(deckId);
        if (row == null || (row.getOwnerUserId() != null && !row.getOwnerUserId().equals(userId))) {
            throw new ApiException(404, "RESOURCE_NOT_FOUND", "牌组模板不存在");
        }
        if (row.getOwnerUserId() == null) {
            throw new ApiException(403, "FORBIDDEN", "系统模板只读，不能修改或删除");
        }
        return row;
    }

    private Map<String, Object> summary(DeckRow row) {
        return map("deckTemplateId", Long.toString(row.getId()), "name", row.getName(),
                "description", row.getDescription() == null ? "" : row.getDescription(),
                "version", row.getVersion(), "isSystem", row.getOwnerUserId() == null,
                "cardCount", 52);
    }

    private Map<String, Object> detail(DeckRow row) {
        Map<String, Object> data = summary(row);
        data.put("cardOrder", readCards(row.getCardOrderJson()));
        return data;
    }

    private String validateName(String raw) {
        if (raw == null) {
            throw new ApiException(400, "VALIDATION_ERROR", "模板名不能为空");
        }
        String value = raw.strip();
        int length = value.codePointCount(0, value.length());
        if (length < 1 || length > 30 || value.codePoints().anyMatch(Character::isISOControl)) {
            throw new ApiException(400, "VALIDATION_ERROR", "模板名需为1—30个非控制字符");
        }
        return value;
    }

    private String validateDescription(String raw) {
        if (raw == null) {
            return "";
        }
        String value = raw.strip();
        if (value.codePointCount(0, value.length()) > 200
                || value.codePoints().anyMatch(Character::isISOControl)) {
            throw new ApiException(400, "VALIDATION_ERROR", "模板说明不能超过200个字符");
        }
        return value;
    }

    private List<String> validateCards(List<String> cards) {
        if (cards == null || cards.size() != 52) {
            throw new ApiException(400, "DECK_INVALID", "牌组必须正好包含52张牌");
        }
        List<String> copy = new ArrayList<>(cards);
        Set<String> unique = new HashSet<>();
        for (String card : copy) {
            if (card == null || !CARD.matcher(card).matches() || !unique.add(card)) {
                throw new ApiException(400, "DECK_INVALID", "牌组包含非法或重复的牌");
            }
        }
        if (!unique.equals(FULL_DECK)) {
            throw new ApiException(400, "DECK_INVALID", "牌组必须覆盖标准52张牌");
        }
        return copy;
    }

    private String writeCards(List<String> cards) {
        try {
            return json.writeValueAsString(cards);
        } catch (Exception error) {
            throw new IllegalStateException(error);
        }
    }

    private List<String> readCards(String value) {
        try {
            return json.readValue(value, new TypeReference<List<String>>() { });
        } catch (Exception error) {
            return List.of();
        }
    }

    private static Set<String> fullDeck() {
        Set<String> result = new HashSet<>();
        for (char rank : "23456789TJQKA".toCharArray()) {
            for (char suit : "cdhs".toCharArray()) {
                result.add("" + rank + suit);
            }
        }
        return result;
    }

    private static Map<String, Object> map(Object... pairs) {
        var result = new LinkedHashMap<String, Object>();
        for (int i = 0; i < pairs.length; i += 2) {
            result.put((String) pairs[i], pairs[i + 1]);
        }
        return result;
    }
}
