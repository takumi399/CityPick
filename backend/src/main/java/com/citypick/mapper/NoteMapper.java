package com.citypick.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.citypick.domain.entity.Note;
import com.citypick.domain.vo.AdminOverviewVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Mapper
public interface NoteMapper extends BaseMapper<Note> {

    List<Note> discoverNotes(@Param("channelId") Long channelId,
                             @Param("tag") String tag,
                             @Param("keyword") String keyword,
                             @Param("cursorTime") LocalDateTime cursorTime,
                             @Param("cursorId") Long cursorId,
                             @Param("limit") int limit);

    List<Note> selectFollowingInboxSeed(@Param("followerId") Long followerId, @Param("limit") int limit);

    List<Note> selectUserNotes(@Param("userId") Long userId,
                               @Param("tab") String tab,
                               @Param("offset") int offset,
                               @Param("limit") int limit);

    long countUserNotes(@Param("userId") Long userId, @Param("tab") String tab);

    List<Note> selectAdminNotes(@Param("status") String status,
                                @Param("channelId") Long channelId,
                                @Param("keyword") String keyword,
                                @Param("offset") int offset,
                                @Param("limit") int limit);

    long countAdminNotes(@Param("status") String status,
                         @Param("channelId") Long channelId,
                         @Param("keyword") String keyword);

    @Select("SELECT * FROM notes WHERE id = #{noteId} FOR UPDATE")
    Note selectByIdForUpdate(@Param("noteId") Long noteId);

    @Update("UPDATE notes SET like_count = like_count + 1 WHERE id = #{noteId}")
    int incrementLikeCount(@Param("noteId") Long noteId);

    @Update("UPDATE notes SET like_count = GREATEST(like_count - 1, 0) WHERE id = #{noteId}")
    int decrementLikeCount(@Param("noteId") Long noteId);

    @Update("UPDATE notes SET bookmark_count = bookmark_count + 1 WHERE id = #{noteId}")
    int incrementBookmarkCount(@Param("noteId") Long noteId);

    @Update("UPDATE notes SET bookmark_count = GREATEST(bookmark_count - 1, 0) WHERE id = #{noteId}")
    int decrementBookmarkCount(@Param("noteId") Long noteId);

    @Update("UPDATE notes SET comment_count = comment_count + 1 WHERE id = #{noteId}")
    int incrementCommentCount(@Param("noteId") Long noteId);

    @Update("UPDATE notes SET comment_count = (SELECT COUNT(*) FROM comments WHERE note_id = #{noteId} AND status = 'ACTIVE') WHERE id = #{noteId}")
    int recomputeCommentCount(@Param("noteId") Long noteId);

    @Update("UPDATE notes SET view_count = view_count + 1 WHERE id = #{noteId}")
    int incrementViewCount(@Param("noteId") Long noteId);

    @Select("SELECT COALESCE(SUM(like_count), 0) FROM notes WHERE author_id = #{authorId} AND status = 'PUBLISHED'")
    long sumLikesReceivedByAuthor(@Param("authorId") Long authorId);

    List<AdminOverviewVO.ChannelStatVO> selectChannelDistribution();

    List<Map<String, Object>> selectDailyNoteStats(@Param("startTime") LocalDateTime startTime);
}
