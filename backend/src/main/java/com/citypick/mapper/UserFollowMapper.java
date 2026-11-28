package com.citypick.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.citypick.domain.entity.UserFollow;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDateTime;
import java.util.List;

@Mapper
public interface UserFollowMapper extends BaseMapper<UserFollow> {
    @Insert("INSERT IGNORE INTO user_follows (follower_id, followee_id, created_at) VALUES (#{followerId}, #{followeeId}, #{createdAt})")
    int insertIgnore(@Param("followerId") Long followerId, @Param("followeeId") Long followeeId, @Param("createdAt") LocalDateTime createdAt);

    @Delete("DELETE FROM user_follows WHERE follower_id = #{followerId} AND followee_id = #{followeeId}")
    int deleteByPair(@Param("followerId") Long followerId, @Param("followeeId") Long followeeId);

    @Select("SELECT followee_id FROM user_follows WHERE follower_id = #{followerId} ORDER BY created_at DESC, id DESC")
    List<Long> selectFolloweeIds(@Param("followerId") Long followerId);

    @Select("SELECT follower_id FROM user_follows WHERE followee_id = #{followeeId} ORDER BY created_at DESC, id DESC")
    List<Long> selectFollowerIds(@Param("followeeId") Long followeeId);

    @Select("SELECT followee_id FROM user_follows WHERE follower_id = #{followerId} ORDER BY created_at DESC, id DESC LIMIT #{limit} OFFSET #{offset}")
    List<Long> selectFolloweeIdsPage(@Param("followerId") Long followerId, @Param("offset") int offset, @Param("limit") int limit);

    @Select("SELECT follower_id FROM user_follows WHERE followee_id = #{followeeId} ORDER BY created_at DESC, id DESC LIMIT #{limit} OFFSET #{offset}")
    List<Long> selectFollowerIdsPage(@Param("followeeId") Long followeeId, @Param("offset") int offset, @Param("limit") int limit);
}
