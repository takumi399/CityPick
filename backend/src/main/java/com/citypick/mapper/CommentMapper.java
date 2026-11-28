package com.citypick.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.citypick.domain.entity.Comment;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Mapper
public interface CommentMapper extends BaseMapper<Comment> {
    @Update("UPDATE comments SET status = 'DELETED' WHERE (id = #{commentId} OR root_id = #{commentId}) AND status = 'ACTIVE'")
    int softDeleteWithReplies(@Param("commentId") Long commentId);

    List<Map<String, Object>> selectDailyCommentStats(@Param("startTime") LocalDateTime startTime);
}
