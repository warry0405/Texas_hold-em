package com.course.holdem.profile;

import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface StatsMapper {
    @Select("SELECT m.mode AS mode, COUNT(*) AS played, "
            + "SUM(CASE WHEN mp.finish_rank = 1 THEN 1 ELSE 0 END) AS wins, "
            + "SUM(CASE WHEN mp.finish_rank = 2 THEN 1 ELSE 0 END) AS losses "
            + "FROM match_player mp JOIN game_match m ON m.id = mp.match_id "
            + "WHERE mp.user_id = #{userId} AND m.status IN ('COMPLETED', 'FORFEITED') "
            + "GROUP BY m.mode")
    List<StatsRow> aggregate(@Param("userId") long userId);
}
