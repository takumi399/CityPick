package com.citypick.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.citypick.aop.AuditLog;
import com.citypick.common.BusinessException;
import com.citypick.common.PageResponse;
import com.citypick.common.TimeUtils;
import com.citypick.domain.dto.ChannelSaveRequest;
import com.citypick.domain.dto.UserStatusRequest;
import com.citypick.domain.entity.Channel;
import com.citypick.domain.entity.Comment;
import com.citypick.domain.entity.Note;
import com.citypick.domain.entity.NoteBookmark;
import com.citypick.domain.entity.NoteLike;
import com.citypick.domain.entity.User;
import com.citypick.domain.enums.CommentStatus;
import com.citypick.domain.enums.NoteStatus;
import com.citypick.domain.enums.UserRole;
import com.citypick.domain.enums.UserStatus;
import com.citypick.domain.vo.AdminOverviewVO;
import com.citypick.domain.vo.AuditLogVO;
import com.citypick.domain.vo.ChannelVO;
import com.citypick.domain.vo.NoteCardVO;
import com.citypick.domain.vo.UserSummaryVO;
import com.citypick.infra.RedisKeys;
import com.citypick.infra.TxAfterCommit;
import com.citypick.mapper.AuditLogMapper;
import com.citypick.mapper.ChannelMapper;
import com.citypick.mapper.CommentMapper;
import com.citypick.mapper.NoteBookmarkMapper;
import com.citypick.mapper.NoteLikeMapper;
import com.citypick.mapper.NoteMapper;
import com.citypick.mapper.UserMapper;
import com.citypick.security.SecurityUtils;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ZSetOperations;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class AdminService {

    private final UserMapper userMapper;
    private final NoteMapper noteMapper;
    private final ChannelMapper channelMapper;
    private final CommentMapper commentMapper;
    private final NoteLikeMapper noteLikeMapper;
    private final NoteBookmarkMapper noteBookmarkMapper;
    private final AuditLogMapper auditLogMapper;
    private final NoteAssembler noteAssembler;
    private final NoteService noteService;
    private final HotRankingService hotRankingService;
    private final FeedInboxService feedInboxService;
    private final StringRedisTemplate redisTemplate;

    public AdminService(UserMapper userMapper,
                        NoteMapper noteMapper,
                        ChannelMapper channelMapper,
                        CommentMapper commentMapper,
                        NoteLikeMapper noteLikeMapper,
                        NoteBookmarkMapper noteBookmarkMapper,
                        AuditLogMapper auditLogMapper,
                        NoteAssembler noteAssembler,
                        NoteService noteService,
                        HotRankingService hotRankingService,
                        FeedInboxService feedInboxService,
                        StringRedisTemplate redisTemplate) {
        this.userMapper = userMapper;
        this.noteMapper = noteMapper;
        this.channelMapper = channelMapper;
        this.commentMapper = commentMapper;
        this.noteLikeMapper = noteLikeMapper;
        this.noteBookmarkMapper = noteBookmarkMapper;
        this.auditLogMapper = auditLogMapper;
        this.noteAssembler = noteAssembler;
        this.noteService = noteService;
        this.hotRankingService = hotRankingService;
        this.feedInboxService = feedInboxService;
        this.redisTemplate = redisTemplate;
    }

    public AdminOverviewVO getOverview() {
        AdminOverviewVO overview = new AdminOverviewVO();

        AdminOverviewVO.KpiVO kpis = new AdminOverviewVO.KpiVO();
        kpis.setTotalUsers(safeCount(userMapper.selectCount(null)));
        kpis.setActiveUsers(safeCount(userMapper.selectCount(
                new LambdaQueryWrapper<User>().eq(User::getStatus, UserStatus.ACTIVE.name()))));
        kpis.setTotalNotes(safeCount(noteMapper.selectCount(
                new LambdaQueryWrapper<Note>().ne(Note::getStatus, NoteStatus.DELETED.name()))));
        kpis.setPublishedNotes(safeCount(noteMapper.selectCount(
                new LambdaQueryWrapper<Note>().eq(Note::getStatus, NoteStatus.PUBLISHED.name()))));
        kpis.setHiddenNotes(safeCount(noteMapper.selectCount(
                new LambdaQueryWrapper<Note>().eq(Note::getStatus, NoteStatus.HIDDEN.name()))));

        long likes = safeCount(noteLikeMapper.selectCount(null));
        long bookmarks = safeCount(noteBookmarkMapper.selectCount(null));
        long comments = safeCount(commentMapper.selectCount(
                new LambdaQueryWrapper<Comment>().eq(Comment::getStatus, CommentStatus.ACTIVE.name())));
        kpis.setTotalLikes(likes);
        kpis.setTotalBookmarks(bookmarks);
        kpis.setTotalComments(comments);
        kpis.setTotalInteractions(likes + bookmarks + comments);
        overview.setKpis(kpis);

        // Last 7 days daily trend
        LocalDate today = LocalDate.now(TimeUtils.APP_ZONE);
        LocalDate startDay = today.minusDays(6);
        LocalDateTime startTime = startDay.atStartOfDay();

        Map<String, Long> dailyNotes = toDayCountMap(noteMapper.selectDailyNoteStats(startTime));
        Map<String, Long> dailyLikes = toDayCountMap(noteLikeMapper.selectDailyLikeStats(startTime));
        Map<String, Long> dailyComments = toDayCountMap(commentMapper.selectDailyCommentStats(startTime));

        List<AdminOverviewVO.DailyTrendVO> trendList = new ArrayList<>(7);
        DateTimeFormatter fmt = DateTimeFormatter.ISO_LOCAL_DATE;
        for (int i = 0; i < 7; i++) {
            String dayStr = startDay.plusDays(i).format(fmt);
            long n = dailyNotes.getOrDefault(dayStr, 0L);
            long l = dailyLikes.getOrDefault(dayStr, 0L);
            long c = dailyComments.getOrDefault(dayStr, 0L);
            AdminOverviewVO.DailyTrendVO item = new AdminOverviewVO.DailyTrendVO();
            item.setDate(dayStr);
            item.setPublishedCount(n);
            item.setNewLikes(l);
            item.setNewComments(c);
            item.setInteractionCount(l + c);
            trendList.add(item);
        }
        overview.setDailyTrend(trendList);
        overview.setChannelShare(noteMapper.selectChannelDistribution());

        // Top 5 hot notes
        Set<ZSetOperations.TypedTuple<String>> top5 = hotRankingService.getTopRanked(5);
        List<AdminOverviewVO.HotTopItemVO> hotItems = new ArrayList<>();
        if (top5 != null && !top5.isEmpty()) {
            List<Long> ids = top5.stream()
                    .filter(t -> t.getValue() != null)
                    .map(t -> Long.parseLong(t.getValue()))
                    .toList();
            Map<Long, Note> noteMap = new HashMap<>();
            if (!ids.isEmpty()) {
                for (Note n : noteMapper.selectBatchIds(ids)) {
                    noteMap.put(n.getId(), n);
                }
            }
            for (ZSetOperations.TypedTuple<String> t : top5) {
                if (t.getValue() == null) continue;
                Long id = Long.parseLong(t.getValue());
                Note n = noteMap.get(id);
                if (n != null && NoteStatus.PUBLISHED.name().equals(n.getStatus())) {
                    AdminOverviewVO.HotTopItemVO hi = new AdminOverviewVO.HotTopItemVO();
                    hi.setNoteId(n.getId());
                    hi.setTitle(n.getTitle());
                    hi.setSpot(n.getSpot());
                    hi.setHotScore(t.getScore() != null ? Math.round(t.getScore() * 100.0) / 100.0 : 0.0);
                    hi.setLikeCount(n.getLikeCount());
                    hi.setBookmarkCount(n.getBookmarkCount());
                    hi.setCommentCount(n.getCommentCount());
                    hotItems.add(hi);
                }
            }
        }
        overview.setHotTop5(hotItems);
        return overview;
    }

    public PageResponse<NoteCardVO> listNotes(String status, Long channelId, String keyword, int page, int size) {
        int safePage = Math.max(1, page);
        int safeSize = Math.max(1, Math.min(size, 50));
        int offset = (safePage - 1) * safeSize;
        String cleanStatus = (status != null && !status.isBlank()) ? status.trim().toUpperCase() : null;
        String cleanKw = (keyword != null && !keyword.isBlank()) ? keyword.trim() : null;

        long total = noteMapper.countAdminNotes(cleanStatus, channelId, cleanKw);
        List<Note> rows = total > 0
                ? noteMapper.selectAdminNotes(cleanStatus, channelId, cleanKw, offset, safeSize)
                : List.of();
        return new PageResponse<>(noteAssembler.toCardList(rows, null, true), total, safePage, safeSize);
    }

    @Transactional
    @AuditLog(action = "NOTE_TAKEDOWN", targetType = "NOTE")
    public NoteCardVO takedownNote(Long id, String reason) {
        Note note = noteMapper.selectById(id);
        if (note == null || NoteStatus.DELETED.name().equals(note.getStatus())) {
            throw BusinessException.notFound("笔记不存在");
        }
        note.setStatus(NoteStatus.HIDDEN.name());
        note.setTakedownReason(reason.trim());
        note.setUpdatedAt(TimeUtils.now());
        noteMapper.updateById(note);

        TxAfterCommit.run(() -> {
            noteService.evictDetailCache(id);
            hotRankingService.removeNote(id);
            feedInboxService.removeNoteFromFollowersInbox(note);
        });

        return noteAssembler.toCardList(List.of(note), null, true).get(0);
    }

    @Transactional
    @AuditLog(action = "NOTE_RESTORE", targetType = "NOTE")
    public NoteCardVO restoreNote(Long id) {
        Note note = noteMapper.selectById(id);
        if (note == null || NoteStatus.DELETED.name().equals(note.getStatus())) {
            throw BusinessException.notFound("笔记不存在");
        }
        note.setStatus(NoteStatus.PUBLISHED.name());
        note.setTakedownReason(null);
        if (note.getPublishedAt() == null) {
            note.setPublishedAt(TimeUtils.now());
        }
        note.setUpdatedAt(TimeUtils.now());
        noteMapper.updateById(note);

        TxAfterCommit.run(() -> {
            noteService.evictDetailCache(id);
            hotRankingService.updateNoteScore(note);
            feedInboxService.fanOutPublish(note);
        });

        return noteAssembler.toCardList(List.of(note), null, true).get(0);
    }

    public List<ChannelVO> listAllChannels() {
        return channelMapper.selectList(
                new LambdaQueryWrapper<Channel>().orderByAsc(Channel::getSortOrder, Channel::getId)
        ).stream().map(MetaService::toChannelVO).toList();
    }

    @Transactional
    @AuditLog(action = "CHANNEL_CREATE", targetType = "CHANNEL")
    public ChannelVO createChannel(ChannelSaveRequest req) {
        String code = req.getCode().trim().toLowerCase();
        Channel existing = channelMapper.selectOne(new LambdaQueryWrapper<Channel>().eq(Channel::getCode, code));
        if (existing != null) {
            throw BusinessException.conflict("频道编码已存在");
        }
        LocalDateTime now = TimeUtils.now();
        Channel channel = new Channel();
        channel.setName(req.getName().trim());
        channel.setCode(code);
        channel.setDescription(req.getDescription() != null ? req.getDescription().trim() : null);
        channel.setSortOrder(req.getSortOrder() != null ? req.getSortOrder() : 0);
        channel.setEnabled(req.getEnabled() != null ? req.getEnabled() : Boolean.TRUE);
        channel.setCreatedAt(now);
        channel.setUpdatedAt(now);
        channelMapper.insert(channel);
        return MetaService.toChannelVO(channel);
    }

    @Transactional
    @AuditLog(action = "CHANNEL_UPDATE", targetType = "CHANNEL")
    public ChannelVO updateChannel(Long id, ChannelSaveRequest req) {
        Channel channel = channelMapper.selectById(id);
        if (channel == null) {
            throw BusinessException.notFound("频道不存在");
        }
        String code = req.getCode().trim().toLowerCase();
        Channel duplicate = channelMapper.selectOne(
                new LambdaQueryWrapper<Channel>().eq(Channel::getCode, code).ne(Channel::getId, id));
        if (duplicate != null) {
            throw BusinessException.conflict("频道编码已存在");
        }
        channel.setName(req.getName().trim());
        channel.setCode(code);
        channel.setDescription(req.getDescription() != null ? req.getDescription().trim() : null);
        if (req.getSortOrder() != null) {
            channel.setSortOrder(req.getSortOrder());
        }
        if (req.getEnabled() != null) {
            channel.setEnabled(req.getEnabled());
        }
        channel.setUpdatedAt(TimeUtils.now());
        channelMapper.updateById(channel);
        return MetaService.toChannelVO(channel);
    }

    public PageResponse<UserSummaryVO> listUsers(String keyword, int page, int size) {
        int safePage = Math.max(1, page);
        int safeSize = Math.max(1, Math.min(size, 50));
        int offset = (safePage - 1) * safeSize;

        LambdaQueryWrapper<User> wrapper = new LambdaQueryWrapper<>();
        if (keyword != null && !keyword.isBlank()) {
            String kw = keyword.trim();
            wrapper.and(w -> w.like(User::getUsername, kw).or().like(User::getNickname, kw));
        }
        long total = safeCount(userMapper.selectCount(wrapper));
        wrapper.orderByDesc(User::getId).last("LIMIT " + safeSize + " OFFSET " + offset);
        List<UserSummaryVO> items = userMapper.selectList(wrapper).stream()
                .map(AuthService::toSummary)
                .toList();
        return new PageResponse<>(items, total, safePage, safeSize);
    }

    @Transactional
    @AuditLog(action = "USER_STATUS_UPDATE", targetType = "USER")
    public UserSummaryVO updateUserStatus(Long id, UserStatusRequest req) {
        User user = userMapper.selectById(id);
        if (user == null) {
            throw BusinessException.notFound("成员不存在");
        }
        String nextStatus = req.getStatus().trim().toUpperCase();
        if (!UserStatus.ACTIVE.name().equals(nextStatus) && !UserStatus.DISABLED.name().equals(nextStatus)) {
            throw BusinessException.badRequest("无效的账号状态");
        }
        if (UserStatus.DISABLED.name().equals(nextStatus)) {
            Long currentUserId = SecurityUtils.getCurrentUserId();
            if (id.equals(currentUserId)) {
                throw BusinessException.badRequest("不能禁用当前登录管理员自身");
            }
            if (UserRole.ADMIN.name().equals(user.getRole())) {
                throw BusinessException.badRequest("不能禁用管理员账号");
            }
        }
        user.setStatus(nextStatus);
        user.setUpdatedAt(TimeUtils.now());
        userMapper.updateById(user);

        boolean disable = UserStatus.DISABLED.name().equals(nextStatus);
        TxAfterCommit.run(() -> {
            String disabledKey = RedisKeys.userDisabled(id);
            if (disable) {
                redisTemplate.opsForValue().set(disabledKey, "1");
            } else {
                redisTemplate.delete(disabledKey);
            }
        });
        return AuthService.toSummary(user);
    }

    public PageResponse<AuditLogVO> listAuditLogs(int page, int size) {
        int safePage = Math.max(1, page);
        int safeSize = Math.max(1, Math.min(size, 50));
        int offset = (safePage - 1) * safeSize;

        long total = safeCount(auditLogMapper.selectCount(null));
        List<AuditLogVO> items = total > 0 ? auditLogMapper.selectAuditLogPage(offset, safeSize) : List.of();
        for (AuditLogVO item : items) {
            UserSummaryVO op = new UserSummaryVO();
            op.setId(item.getOperatorId());
            op.setUsername(item.getOperatorUsername());
            op.setNickname(item.getOperatorNickname());
            item.setOperator(op);
        }
        return new PageResponse<>(items, total, safePage, safeSize);
    }

    private long safeCount(Long val) {
        return val != null ? val : 0L;
    }

    private Map<String, Long> toDayCountMap(List<Map<String, Object>> rows) {
        Map<String, Long> map = new HashMap<>();
        if (rows != null) {
            for (Map<String, Object> row : rows) {
                Object dayObj = row.get("day_str");
                Object cntObj = row.get("cnt");
                if (dayObj != null && cntObj != null) {
                    map.put(String.valueOf(dayObj), ((Number) cntObj).longValue());
                }
            }
        }
        return map;
    }
}
