package com.course.holdem.auth;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface UserMapper {
    @Select("SELECT id, username, username_normalized, password_hash, nickname, avatar_id, created_at, updated_at "
            + "FROM app_user WHERE username_normalized = #{normalized}")
    UserRow findByNormalized(@Param("normalized") String normalized);

    @Select("SELECT id, username, username_normalized, password_hash, nickname, avatar_id, created_at, updated_at "
            + "FROM app_user WHERE id = #{id}")
    UserRow findById(@Param("id") long id);

    @Insert("INSERT INTO app_user (username, username_normalized, password_hash, nickname, avatar_id, created_at, updated_at) "
            + "VALUES (#{username}, #{usernameNormalized}, #{passwordHash}, #{nickname}, #{avatarId}, #{createdAt}, #{updatedAt})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(UserRow row);

    @Update("UPDATE app_user SET nickname = #{nickname}, avatar_id = #{avatarId}, updated_at = #{updatedAt} WHERE id = #{id}")
    int updateProfile(UserRow row);
}
