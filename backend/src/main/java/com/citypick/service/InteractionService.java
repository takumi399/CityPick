package com.citypick.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.citypick.common.BusinessException;
import com.citypick.common.PageResponse;
import com.citypick.common.TimeUtils;
import com.citypick.domain.dto.CommentCreateRequest;
import com.citypick.domain.entity.Comment;
import com.citypick.domain.entity.Note;
import com.citypick.domain.entity.User;
import com.citypick.domain.enums.CommentStatus;
import com.citypick.domain.enums.NoteStatus;
import com.citypick.domain.vo.CommentVO;
import com.citypick.domain.vo.InteractionResultVO;
import com.citypick.infra.TxAfterCommit;
import com.citypick.mapper.CommentMapper;
import com.citypick.mapper.NoteBookmarkMapper;
import com.citypick.mapper.NoteLikeMapper;
import com.citypick.mapper.NoteMapper;
import com.citypick.mapper.UserMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class InteractionService {

    private final NoteMapper noteMapper;
    private final NoteLikeMapper noteLikeMapper;
    private final NoteBookmarkMapper noteBookmarkMapper;
    private final CommentMapper commentMapper;
    private final UserMapper userMapper;
    private final NoteService noteService;
    private final HotRankingService hotRankingService;

    public InteractionService(NoteMapper noteMapper,
                              NoteLikeMapper noteLikeMapper,
                              NoteBookmarkMapper noteBookmarkMapper,
                              CommentMapper commentMapper,
                              UserMapper userMapper,
                              NoteService noteService,
                              HotRankingService hotRankingService) {
        this.noteMapper = noteMapper;
        this.noteLikeMapper = noteLikeMapper;
        this.noteBookmarkMapper = noteBookmarkMapper;
        this.commentMapper = commentMapper;
        this.userMapper = userMapper;
        this.noteService = noteService;
        this.hotRankingService = hotRankingService;
    }

    @Transactional
    public InteractionResultVO likeNote(Long noteId, Long userId) {
        Note note = requirePublishedNoteForUpdate(noteId);
        int inserted = noteLikeMapper.insertIgnore(noteId, userId, TimeUtils.now());
        if (inserted > 0) {
            noteMapper.incrementLikeCount(noteId);
        }
        Note latest = noteMapper.selectById(noteId);
        double hotScore = hotRankingService.computeHotScore(latest, TimeUtils.now());
        TxAfterCommit.run(() -> {
            noteService.evictDetailCache(noteId);
            hotRankingService.updateNoteScore(latest);
        });

        InteractionResultVO vo = new InteractionResultVO();
        vo.setLiked(true);
        vo.setLikeCount(latest.getLikeCount());
        vo.setHotScore(hotScore);
        return vo;
    }

    @Transactional
    public InteractionResultVO unlikeNote(Long noteId, Long userId) {
        requirePublishedNoteForUpdate(noteId);
        int deleted = noteLikeMapper.deleteByNoteAndUser(noteId, userId);
        if (deleted > 0) {
            noteMapper.decrementLikeCount(noteId);
        }
        Note latest = noteMapper.selectById(noteId);
        double hotScore = hotRankingService.computeHotScore(latest, TimeUtils.now());
        TxAfterCommit.run(() -> {
            noteService.evictDetailCache(noteId);
            hotRankingService.updateNoteScore(latest);
        });

        InteractionResultVO vo = new InteractionResultVO();
        vo.setLiked(false);
        vo.setLikeCount(latest.getLikeCount());
        vo.setHotScore(hotScore);
        return vo;
    }

    @Transactional
    public InteractionResultVO bookmarkNote(Long noteId, Long userId) {
        requirePublishedNoteForUpdate(noteId);
        int inserted = noteBookmarkMapper.insertIgnore(noteId, userId, TimeUtils.now());
        if (inserted > 0) {
            noteMapper.incrementBookmarkCount(noteId);
        }
        Note latest = noteMapper.selectById(noteId);
        double hotScore = hotRankingService.computeHotScore(latest, TimeUtils.now());
        TxAfterCommit.run(() -> {
            noteService.evictDetailCache(noteId);
            hotRankingService.updateNoteScore(latest);
        });

        InteractionResultVO vo = new InteractionResultVO();
        vo.setBookmarked(true);
        vo.setBookmarkCount(latest.getBookmarkCount());
        vo.setHotScore(hotScore);
        return vo;
    }

    @Transactional
    public InteractionResultVO unbookmarkNote(Long noteId, Long userId) {
        requirePublishedNoteForUpdate(noteId);
        int deleted = noteBookmarkMapper.deleteByNoteAndUser(noteId, userId);
        if (deleted > 0) {
            noteMapper.decrementBookmarkCount(noteId);
        }
        Note latest = noteMapper.selectById(noteId);
        double hotScore = hotRankingService.computeHotScore(latest, TimeUtils.now());
        TxAfterCommit.run(() -> {
            noteService.evictDetailCache(noteId);
            hotRankingService.updateNoteScore(latest);
        });

        InteractionResultVO vo = new InteractionResultVO();
        vo.setBookmarked(false);
        vo.setBookmarkCount(latest.getBookmarkCount());
        vo.setHotScore(hotScore);
        return vo;
    }

    public PageResponse<CommentVO> getComments(Long noteId, Long viewerId, boolean isAdmin, int page, int size) {
        Note note = noteMapper.selectById(noteId);
        if (note == null || NoteStatus.DELETED.name().equals(note.getStatus())) {
            throw BusinessException.notFound("笔记不存在");
        }
        if (!NoteStatus.PUBLISHED.name().equals(note.getStatus())) {
            if (viewerId == null || (!note.getAuthorId().equals(viewerId) && !isAdmin)) {
                throw BusinessException.notFound("笔记不存在或已下架");
            }
        }

        int safePage = Math.max(1, page);
        int safeSize = Math.max(1, Math.min(size, 50));
        int offset = (safePage - 1) * safeSize;

        Long totalRoots = commentMapper.selectCount(
                new LambdaQueryWrapper<Comment>()
                        .eq(Comment::getNoteId, noteId)
                        .isNull(Comment::getRootId)
                        .eq(Comment::getStatus, CommentStatus.ACTIVE.name())
        );
        long total = totalRoots != null ? totalRoots : 0L;
        if (total == 0) {
            return new PageResponse<>(List.of(), 0, safePage, safeSize);
        }

        List<Comment> roots = commentMapper.selectList(
                new LambdaQueryWrapper<Comment>()
                        .eq(Comment::getNoteId, noteId)
                        .isNull(Comment::getRootId)
                        .eq(Comment::getStatus, CommentStatus.ACTIVE.name())
                        .orderByDesc(Comment::getCreatedAt, Comment::getId)
                        .last("LIMIT " + safeSize + " OFFSET " + offset)
        );
        if (roots.isEmpty()) {
            return new PageResponse<>(List.of(), total, safePage, safeSize);
        }

        List<Long> rootIds = roots.stream().map(Comment::getId).toList();
        List<Comment> replies = commentMapper.selectList(
                new LambdaQueryWrapper<Comment>()
                        .eq(Comment::getNoteId, noteId)
                        .in(Comment::getRootId, rootIds)
                        .eq(Comment::getStatus, CommentStatus.ACTIVE.name())
                        .orderByAsc(Comment::getCreatedAt, Comment::getId)
        );

        Set<Long> userIds = new HashSet<>();
        for (Comment c : roots) {
            userIds.add(c.getUserId());
        }
        for (Comment r : replies) {
            userIds.add(r.getUserId());
            if (r.getReplyToUserId() != null) {
                userIds.add(r.getReplyToUserId());
            }
        }
        Map<Long, User> userMap = new HashMap<>();
        if (!userIds.isEmpty()) {
            for (User u : userMapper.selectBatchIds(userIds)) {
                userMap.put(u.getId(), u);
            }
        }

        Map<Long, List<CommentVO>> replyMap = new HashMap<>();
        for (Comment r : replies) {
            CommentVO rvo = toCommentVO(r, userMap, false);
            replyMap.computeIfAbsent(r.getRootId(), k -> new ArrayList<>()).add(rvo);
        }

        List<CommentVO> result = new ArrayList<>(roots.size());
        for (Comment root : roots) {
            CommentVO vo = toCommentVO(root, userMap, true);
            vo.setReplies(replyMap.getOrDefault(root.getId(), List.of()));
            result.add(vo);
        }
        return new PageResponse<>(result, total, safePage, safeSize);
    }

    @Transactional
    public CommentVO createComment(Long noteId, Long userId, CommentCreateRequest req) {
        requirePublishedNote(noteId);

        Long rootId = req.getRootId();
        Long replyToUserId = req.getReplyToUserId();
        if (rootId != null) {
            Comment root = commentMapper.selectById(rootId);
            if (root == null
                    || !noteId.equals(root.getNoteId())
                    || !CommentStatus.ACTIVE.name().equals(root.getStatus())) {
                throw BusinessException.badRequest("目标一级评论不存在或已删除");
            }
            if (root.getRootId() != null) {
                throw BusinessException.badRequest("仅支持两级评论，禁止三级嵌套回复");
            }
            if (replyToUserId == null) {
                replyToUserId = root.getUserId();
            }
        }

        Comment comment = new Comment();
        comment.setNoteId(noteId);
        comment.setUserId(userId);
        comment.setRootId(rootId);
        comment.setReplyToUserId(replyToUserId);
        comment.setContent(req.getContent().trim());
        comment.setStatus(CommentStatus.ACTIVE.name());
        comment.setCreatedAt(TimeUtils.now());
        commentMapper.insert(comment);

        noteMapper.incrementCommentCount(noteId);
        Note latest = noteMapper.selectById(noteId);
        TxAfterCommit.run(() -> {
            noteService.evictDetailCache(noteId);
            hotRankingService.updateNoteScore(latest);
        });

        Map<Long, User> userMap = new HashMap<>();
        userMap.put(userId, userMapper.selectById(userId));
        if (replyToUserId != null) {
            userMap.put(replyToUserId, userMapper.selectById(replyToUserId));
        }
        return toCommentVO(comment, userMap, rootId == null);
    }

    @Transactional
    public void deleteComment(Long commentId, Long actorId, boolean isAdmin) {
        Comment comment = commentMapper.selectById(commentId);
        if (comment == null || !CommentStatus.ACTIVE.name().equals(comment.getStatus())) {
            throw BusinessException.notFound("评论不存在");
        }
        Note note = noteMapper.selectById(comment.getNoteId());
        if (note == null) {
            throw BusinessException.notFound("所属笔记不存在");
        }
        boolean canDelete = isAdmin
                || comment.getUserId().equals(actorId)
                || note.getAuthorId().equals(actorId);
        if (!canDelete) {
            throw BusinessException.forbidden("无权删除该评论");
        }

        if (comment.getRootId() == null) {
            commentMapper.softDeleteWithReplies(commentId);
        } else {
            comment.setStatus(CommentStatus.DELETED.name());
            commentMapper.updateById(comment);
        }

        Long noteId = note.getId();
        noteMapper.recomputeCommentCount(noteId);
        Note latest = noteMapper.selectById(noteId);
        TxAfterCommit.run(() -> {
            noteService.evictDetailCache(noteId);
            hotRankingService.updateNoteScore(latest);
        });
    }

    private Note requirePublishedNote(Long noteId) {
        Note note = noteMapper.selectById(noteId);
        if (note == null || !NoteStatus.PUBLISHED.name().equals(note.getStatus())) {
            throw BusinessException.notFound("笔记不存在或未发布");
        }
        return note;
    }

    private Note requirePublishedNoteForUpdate(Long noteId) {
        Note note = noteMapper.selectByIdForUpdate(noteId);
        if (note == null || !NoteStatus.PUBLISHED.name().equals(note.getStatus())) {
            throw BusinessException.notFound("笔记不存在或未发布");
        }
        return note;
    }

    private CommentVO toCommentVO(Comment comment, Map<Long, User> userMap, boolean initReplies) {
        CommentVO vo = new CommentVO();
        vo.setId(comment.getId());
        vo.setNoteId(comment.getNoteId());
        vo.setUserId(comment.getUserId());
        vo.setRootId(comment.getRootId());
        vo.setReplyToUserId(comment.getReplyToUserId());
        vo.setContent(comment.getContent());
        vo.setStatus(comment.getStatus());
        vo.setCreatedAt(comment.getCreatedAt());
        vo.setUser(AuthService.toSummary(userMap.get(comment.getUserId())));
        if (comment.getReplyToUserId() != null) {
            vo.setReplyToUser(AuthService.toSummary(userMap.get(comment.getReplyToUserId())));
        }
        if (initReplies) {
            vo.setReplies(List.of());
        }
        return vo;
    }
}
