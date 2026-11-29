package com.course.holdem.history;

import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface HistoryMapper {
    @Insert("INSERT INTO game_match (room_id, room_code, mode, status, table_capacity, initial_total, "
            + "small_blind, big_blind, initial_stack, bot_profile, deck_snapshot_json, started_at) "
            + "VALUES (#{roomId}, #{roomCode}, #{mode}, #{status}, #{tableCapacity}, #{initialTotal}, "
            + "#{smallBlind}, #{bigBlind}, #{initialStack}, #{botProfile}, #{deckSnapshotJson}, #{startedAt})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insertMatch(MatchRow row);

    @Insert("INSERT INTO match_player (match_id, seat, participant_type, user_id, display_name_snapshot, "
            + "avatar_snapshot, current_stack, cash_out_stack) "
            + "VALUES (#{matchId}, #{seat}, #{participantType}, #{userId}, #{displayNameSnapshot}, "
            + "#{avatarSnapshot}, #{currentStack}, #{cashOutStack})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insertPlayer(PlayerRow row);

    @Insert("INSERT INTO game_hand (match_id, hand_no, button_seat, status, start_stacks_json, started_at) "
            + "VALUES (#{matchId}, #{handNo}, #{buttonSeat}, #{status}, #{startStacksJson}, #{startedAt})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insertHand(HandRow row);

    @Update("UPDATE game_hand SET status = 'COMPLETED', end_reason = #{endReason}, board_json = #{boardJson}, "
            + "revealed_holes_json = #{revealedHolesJson}, result_json = #{resultJson}, ended_at = #{endedAt} "
            + "WHERE id = #{handId}")
    int finishHand(@Param("handId") long handId, @Param("endReason") String endReason,
                   @Param("boardJson") String boardJson, @Param("revealedHolesJson") String revealedHolesJson,
                   @Param("resultJson") String resultJson, @Param("endedAt") LocalDateTime endedAt);

    @Insert("INSERT INTO hand_action (hand_id, seq, turn_id, seat, street, action_type, raise_to, chips_paid, "
            + "source, created_at) VALUES (#{handId}, #{seq}, #{turnId}, #{seat}, #{street}, #{actionType}, "
            + "#{raiseTo}, #{chipsPaid}, #{source}, #{createdAt})")
    int insertAction(ActionRow row);

    @Update("UPDATE game_match SET status = #{status}, end_reason = #{endReason}, "
            + "winner_seats_json = #{winnerSeatsJson}, ended_at = #{endedAt} WHERE id = #{matchId}")
    int finishMatch(@Param("matchId") long matchId, @Param("status") String status,
                    @Param("endReason") String endReason, @Param("winnerSeatsJson") String winnerSeatsJson,
                    @Param("endedAt") LocalDateTime endedAt);

    @Update("UPDATE match_player SET current_stack = #{currentStack}, cash_out_stack = #{cashOutStack}, "
            + "finish_rank = #{finishRank}, eliminated_at = #{eliminatedAt} "
            + "WHERE match_id = #{matchId} AND seat = #{seat}")
    int finishPlayer(@Param("matchId") long matchId, @Param("seat") int seat,
                     @Param("currentStack") long currentStack, @Param("cashOutStack") long cashOutStack,
                     @Param("finishRank") Integer finishRank, @Param("eliminatedAt") LocalDateTime eliminatedAt);

    @Update("UPDATE game_match SET status = 'ABORTED', end_reason = 'SERVER_RESTART', ended_at = #{now} "
            + "WHERE status = 'ACTIVE'")
    int abortActiveMatches(@Param("now") LocalDateTime now);

    @Update("UPDATE game_hand SET status = 'ABORTED', ended_at = #{now} WHERE status = 'ACTIVE'")
    int abortActiveHands(@Param("now") LocalDateTime now);

    @Select("<script>SELECT m.id, m.room_id, m.room_code, m.mode, m.status, m.end_reason, m.table_capacity, "
            + "m.initial_total, m.small_blind, m.big_blind, m.initial_stack, m.winner_seats_json, m.bot_profile, "
            + "m.started_at, m.ended_at, mp.seat AS self_seat "
            + "FROM game_match m JOIN match_player mp ON mp.match_id = m.id "
            + "WHERE mp.user_id = #{userId} "
            + "<if test='mode != null'>AND m.mode = #{mode} </if>"
            + "<if test='tableCapacity != null'>AND m.table_capacity = #{tableCapacity} </if>"
            + "ORDER BY m.started_at DESC, m.id DESC LIMIT #{limit} OFFSET #{offset}</script>")
    List<MatchRow> listMatches(@Param("userId") long userId, @Param("mode") String mode,
                               @Param("tableCapacity") Integer tableCapacity,
                               @Param("limit") int limit, @Param("offset") int offset);

    @Select("<script>SELECT COUNT(*) FROM game_match m JOIN match_player mp ON mp.match_id = m.id "
            + "WHERE mp.user_id = #{userId} "
            + "<if test='mode != null'>AND m.mode = #{mode} </if>"
            + "<if test='tableCapacity != null'>AND m.table_capacity = #{tableCapacity} </if>"
            + "</script>")
    int countMatches(@Param("userId") long userId, @Param("mode") String mode,
                     @Param("tableCapacity") Integer tableCapacity);

    @Select("SELECT m.id, m.room_id, m.room_code, m.mode, m.status, m.end_reason, m.table_capacity, "
            + "m.initial_total, m.small_blind, m.big_blind, m.initial_stack, m.winner_seats_json, m.bot_profile, "
            + "m.started_at, m.ended_at, mp.seat AS self_seat "
            + "FROM game_match m JOIN match_player mp ON mp.match_id = m.id "
            + "WHERE m.id = #{matchId} AND mp.user_id = #{userId}")
    MatchRow findMatch(@Param("matchId") long matchId, @Param("userId") long userId);

    @Select("SELECT id, match_id, seat, participant_type, user_id, display_name_snapshot, avatar_snapshot, "
            + "current_stack, cash_out_stack, finish_rank, eliminated_at FROM match_player "
            + "WHERE match_id = #{matchId} ORDER BY seat")
    List<PlayerRow> listParticipants(@Param("matchId") long matchId);

    @Select("SELECT id, match_id, hand_no, button_seat, status, end_reason, start_stacks_json, board_json, "
            + "revealed_holes_json, result_json, started_at, ended_at FROM game_hand "
            + "WHERE match_id = #{matchId} ORDER BY hand_no")
    List<HandRow> listHands(@Param("matchId") long matchId);

    @Select("SELECT h.id, h.match_id, h.hand_no, h.button_seat, h.status, h.end_reason, h.start_stacks_json, "
            + "h.board_json, h.revealed_holes_json, h.result_json, h.started_at, h.ended_at "
            + "FROM game_hand h JOIN game_match m ON m.id = h.match_id "
            + "JOIN match_player mp ON mp.match_id = m.id "
            + "WHERE h.id = #{handId} AND mp.user_id = #{userId}")
    HandRow findHand(@Param("handId") long handId, @Param("userId") long userId);

    @Select("SELECT id, hand_id, seq, request_id, turn_id, seat, street, action_type, raise_to, chips_paid, "
            + "source, created_at FROM hand_action WHERE hand_id = #{handId} ORDER BY seq")
    List<ActionRow> listActions(@Param("handId") long handId);
}
