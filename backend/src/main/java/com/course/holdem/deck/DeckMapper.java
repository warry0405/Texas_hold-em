package com.course.holdem.deck;

import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface DeckMapper {
    @Select("SELECT id, owner_user_id, name, description, card_order_json, version, created_at, updated_at, "
            + "deleted_at FROM deck_template WHERE deleted_at IS NULL "
            + "AND (owner_user_id IS NULL OR owner_user_id = #{userId}) "
            + "ORDER BY CASE WHEN owner_user_id IS NULL THEN 0 ELSE 1 END, created_at DESC, id DESC "
            + "LIMIT #{limit} OFFSET #{offset}")
    List<DeckRow> list(@Param("userId") long userId, @Param("limit") int limit, @Param("offset") int offset);

    @Select("SELECT COUNT(*) FROM deck_template WHERE deleted_at IS NULL "
            + "AND (owner_user_id IS NULL OR owner_user_id = #{userId})")
    int count(@Param("userId") long userId);

    @Select("SELECT id, owner_user_id, name, description, card_order_json, version, created_at, updated_at, "
            + "deleted_at FROM deck_template WHERE id = #{id} AND deleted_at IS NULL")
    DeckRow find(@Param("id") long id);

    @Insert("INSERT INTO deck_template (owner_user_id, name, description, card_order_json, version, "
            + "created_at, updated_at) VALUES (#{ownerUserId}, #{name}, #{description}, #{cardOrderJson}, "
            + "#{version}, #{createdAt}, #{updatedAt})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(DeckRow row);

    @Update("UPDATE deck_template SET name = #{name}, description = #{description}, "
            + "card_order_json = #{cardOrderJson}, version = version + 1, updated_at = #{updatedAt} "
            + "WHERE id = #{id} AND owner_user_id = #{ownerUserId} AND deleted_at IS NULL "
            + "AND version = #{version}")
    int update(@Param("id") long id, @Param("ownerUserId") long ownerUserId, @Param("name") String name,
               @Param("description") String description, @Param("cardOrderJson") String cardOrderJson,
               @Param("version") int version, @Param("updatedAt") LocalDateTime updatedAt);

    @Update("UPDATE deck_template SET deleted_at = #{deletedAt}, updated_at = #{deletedAt} "
            + "WHERE id = #{id} AND owner_user_id = #{ownerUserId} AND deleted_at IS NULL")
    int softDelete(@Param("id") long id, @Param("ownerUserId") long ownerUserId,
                   @Param("deletedAt") LocalDateTime deletedAt);

    @Select("SELECT COUNT(*) FROM deck_template WHERE owner_user_id = #{userId} AND deleted_at IS NULL")
    int countOwned(@Param("userId") long userId);
}
