package com.citypick.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.citypick.domain.entity.NoteLike;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Mapper
public interface NoteLikeMapper extends BaseMapper<NoteLike> {
    @Insert("INSERT IGNORE INTO note_likes (note_id, user_id, created_at) VALUES (#{noteId}, #{userId}, #{createdAt})")
    int insertIgnore(@Param("noteId") Long noteId, @Param("userId") Long userId, @Param("createdAt") LocalDateTime createdAt);

    @Delete("DELETE FROM note_likes WHERE note_id = #{noteId} AND user_id = #{userId}")
    int deleteByNoteAndUser(@Param("noteId") Long noteId, @Param("userId") Long userId);

    List<Long> selectLikedNoteIds(@Param("userId") Long userId, @Param("noteIds") List<Long> noteIds);

    List<Map<String, Object>> selectDailyLikeStats(@Param("startTime") LocalDateTime startTime);
}
