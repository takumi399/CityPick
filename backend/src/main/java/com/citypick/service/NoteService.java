package com.citypick.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.citypick.common.BusinessException;
import com.citypick.common.CursorPageResponse;
import com.citypick.common.PageResponse;
import com.citypick.common.TimeUtils;
import com.citypick.domain.dto.NoteSaveRequest;
import com.citypick.domain.entity.Channel;
import com.citypick.domain.entity.Note;
import com.citypick.domain.entity.NoteImage;
import com.citypick.domain.entity.NoteTag;
import com.citypick.domain.entity.Tag;
import com.citypick.domain.enums.NoteStatus;
import com.citypick.domain.vo.NoteCardVO;
import com.citypick.domain.vo.NoteDetailVO;
import com.citypick.infra.RedisKeys;
import com.citypick.infra.TxAfterCommit;
import com.citypick.mapper.ChannelMapper;
import com.citypick.mapper.NoteBookmarkMapper;
import com.citypick.mapper.NoteImageMapper;
import com.citypick.mapper.NoteLikeMapper;
import com.citypick.mapper.NoteMapper;
import com.citypick.mapper.NoteTagMapper;
import com.citypick.mapper.TagMapper;
import com.citypick.mapper.UserFollowMapper;
import com.citypick.mapper.UserMapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ZSetOperations;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

@Service
public class NoteService {

    private static final String NULL_SENTINEL = "__NULL__";
    private static final Duration NULL_TTL = Duration.ofSeconds(60);
    private static final Duration VIEW_DEDUP_TTL = Duration.ofMinutes(5);
    private static final DefaultRedisScript<Long> UNLOCK_SCRIPT = new DefaultRedisScript<>(
            "if redis.call('get', KEYS[1]) == ARGV[1] then return redis.call('del', KEYS[1]) else return 0 end",
            Long.class
    );

    private final NoteMapper noteMapper;
    private final NoteImageMapper noteImageMapper;
    private final TagMapper tagMapper;
    private final NoteTagMapper noteTagMapper;
    private final ChannelMapper channelMapper;
    private final UserMapper userMapper;
    private final UserFollowMapper userFollowMapper;
    private final NoteLikeMapper noteLikeMapper;
    private final NoteBookmarkMapper noteBookmarkMapper;
    private final NoteAssembler noteAssembler;
    private final HotRankingService hotRankingService;
    private final FeedInboxService feedInboxService;
    private final FollowService followService;
    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;
    private final boolean allowCacheBypass;

    public NoteService(NoteMapper noteMapper,
                       NoteImageMapper noteImageMapper,
                       TagMapper tagMapper,
                       NoteTagMapper noteTagMapper,
                       ChannelMapper channelMapper,
                       UserMapper userMapper,
                       UserFollowMapper userFollowMapper,
                       NoteLikeMapper noteLikeMapper,
                       NoteBookmarkMapper noteBookmarkMapper,
                       NoteAssembler noteAssembler,
                       HotRankingService hotRankingService,
                       FeedInboxService feedInboxService,
                       FollowService followService,
                       StringRedisTemplate redisTemplate,
                       ObjectMapper objectMapper,
                       @Value("${citypick.benchmark.allow-cache-bypass:false}") boolean allowCacheBypass) {
        this.noteMapper = noteMapper;
        this.noteImageMapper = noteImageMapper;
        this.tagMapper = tagMapper;
        this.noteTagMapper = noteTagMapper;
        this.channelMapper = channelMapper;
        this.userMapper = userMapper;
        this.userFollowMapper = userFollowMapper;
        this.noteLikeMapper = noteLikeMapper;
        this.noteBookmarkMapper = noteBookmarkMapper;
        this.noteAssembler = noteAssembler;
        this.hotRankingService = hotRankingService;
        this.feedInboxService = feedInboxService;
        this.followService = followService;
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
        this.allowCacheBypass = allowCacheBypass;
    }

    public CursorPageResponse<NoteCardVO> discover(Long channelId,
                                                   String tag,
                                                   String keyword,
                                                   String cursor,
                                                   int limit,
                                                   Long viewerId) {
        int safeLimit = Math.max(1, Math.min(limit, 30));
        CursorPoint cp = parseCursor(cursor);
        String trimmedTag = (tag != null && !tag.isBlank()) ? tag.trim() : null;
        String trimmedKw = (keyword != null && !keyword.isBlank()) ? keyword.trim() : null;

        List<Note> rows = noteMapper.discoverNotes(
                channelId,
                trimmedTag,
                trimmedKw,
                cp != null ? cp.time : null,
                cp != null ? cp.id : null,
                safeLimit + 1
        );

        boolean hasMore = rows.size() > safeLimit;
        List<Note> pageRows = hasMore ? rows.subList(0, safeLimit) : rows;
        String nextCursor = null;
        if (hasMore && !pageRows.isEmpty()) {
            Note last = pageRows.get(pageRows.size() - 1);
            nextCursor = formatCursor(last.getPublishedAt(), last.getId());
        }
        List<NoteCardVO> items = noteAssembler.toCardList(pageRows, viewerId, false);
        return new CursorPageResponse<>(items, nextCursor, hasMore);
    }

    public CursorPageResponse<NoteCardVO> followingFeed(Long userId, String cursor, int limit) {
        int safeLimit = Math.max(1, Math.min(limit, 30));
        CursorPoint cp = parseCursor(cursor);

        String inboxKey = RedisKeys.feedInbox(userId);
        if (!Boolean.TRUE.equals(redisTemplate.hasKey(inboxKey))) {
            feedInboxService.rebuildInbox(userId);
        }

        List<Long> followeeIds = userFollowMapper.selectFolloweeIds(userId);
        if (followeeIds.isEmpty()) {
            return new CursorPageResponse<>(List.of(), null, false);
        }
        Set<Long> followeeSet = new HashSet<>(followeeIds);

        double maxScore = cp != null ? TimeUtils.toEpochMilli(cp.time) : Double.POSITIVE_INFINITY;
        Set<String> candidateIds = redisTemplate.opsForZSet().reverseRangeByScore(inboxKey, 0, maxScore);
        if (candidateIds == null || candidateIds.isEmpty()) {
            return new CursorPageResponse<>(List.of(), null, false);
        }

        List<Long> idList = candidateIds.stream().map(Long::parseLong).toList();
        List<Note> fetchedNotes = noteMapper.selectBatchIds(idList);
        Map<Long, Note> noteMap = new HashMap<>();
        for (Note n : fetchedNotes) {
            noteMap.put(n.getId(), n);
        }

        List<String> staleMembers = new ArrayList<>();
        List<Note> validNotes = new ArrayList<>();
        for (Long noteId : idList) {
            Note note = noteMap.get(noteId);
            if (note == null
                    || !NoteStatus.PUBLISHED.name().equals(note.getStatus())
                    || !followeeSet.contains(note.getAuthorId())
                    || note.getPublishedAt() == null) {
                staleMembers.add(String.valueOf(noteId));
                continue;
            }
            if (cp != null) {
                int cmp = note.getPublishedAt().compareTo(cp.time);
                if (cmp > 0 || (cmp == 0 && note.getId() >= cp.id)) {
                    continue;
                }
            }
            validNotes.add(note);
        }

        if (!staleMembers.isEmpty()) {
            redisTemplate.opsForZSet().remove(inboxKey, staleMembers.toArray());
        }

        validNotes.sort(Comparator.comparing(Note::getPublishedAt).reversed()
                .thenComparing(Note::getId, Comparator.reverseOrder()));

        boolean hasMore = validNotes.size() > safeLimit;
        List<Note> pageRows = hasMore ? validNotes.subList(0, safeLimit) : validNotes;
        String nextCursor = null;
        if (hasMore && !pageRows.isEmpty()) {
            Note last = pageRows.get(pageRows.size() - 1);
            nextCursor = formatCursor(last.getPublishedAt(), last.getId());
        }
        return new CursorPageResponse<>(noteAssembler.toCardList(pageRows, userId, false), nextCursor, hasMore);
    }

    public Map<String, Object> hotRanking(int limit, Long viewerId) {
        int safeLimit = Math.max(1, Math.min(limit, 50));
        Set<ZSetOperations.TypedTuple<String>> tuples = hotRankingService.getTopRanked(safeLimit);
        if (tuples == null || tuples.isEmpty()) {
            return Map.of("items", List.of());
        }

        List<Long> orderedIds = new ArrayList<>();
        Map<Long, Double> scoreMap = new HashMap<>();
        for (ZSetOperations.TypedTuple<String> t : tuples) {
            if (t.getValue() != null) {
                Long id = Long.parseLong(t.getValue());
                orderedIds.add(id);
                scoreMap.put(id, t.getScore() != null ? Math.round(t.getScore() * 100.0) / 100.0 : 0.0);
            }
        }

        List<Note> notes = orderedIds.isEmpty() ? List.of() : noteMapper.selectBatchIds(orderedIds);
        Map<Long, Note> noteMap = new HashMap<>();
        for (Note n : notes) {
            if (NoteStatus.PUBLISHED.name().equals(n.getStatus())) {
                noteMap.put(n.getId(), n);
            }
        }

        List<Note> orderedPublished = new ArrayList<>();
        for (Long id : orderedIds) {
            Note n = noteMap.get(id);
            if (n != null) {
                orderedPublished.add(n);
            }
        }

        List<NoteCardVO> cards = noteAssembler.toCardList(orderedPublished, viewerId, false);
        for (int i = 0; i < cards.size(); i++) {
            NoteCardVO card = cards.get(i);
            card.setRank(i + 1);
            Double zScore = scoreMap.get(card.getId());
            if (zScore != null) {
                card.setHotScore(zScore);
            }
        }
        return Map.of("items", cards);
    }

    @Transactional
    public NoteDetailVO createNote(Long authorId, NoteSaveRequest req) {
        Channel channel = validateChannel(req.getChannelId());
        boolean publish = req.resolvePublishFlag();
        List<String> images = normalizeImages(req.getImageUrls(), publish);
        List<String> tags = normalizeTags(req.getTags());

        LocalDateTime now = TimeUtils.now();
        Note note = new Note();
        note.setAuthorId(authorId);
        note.setChannelId(channel.getId());
        note.setTitle(req.getTitle().trim());
        note.setContent(req.getContent().trim());
        note.setSpot(req.getSpot() != null && !req.getSpot().isBlank() ? req.getSpot().trim() : null);
        note.setCoverUrl(images.isEmpty() ? null : images.get(0));
        note.setStatus(publish ? NoteStatus.PUBLISHED.name() : NoteStatus.DRAFT.name());
        note.setLikeCount(0);
        note.setBookmarkCount(0);
        note.setCommentCount(0);
        note.setViewCount(0);
        note.setPublishedAt(publish ? now : null);
        note.setCreatedAt(now);
        note.setUpdatedAt(now);
        noteMapper.insert(note);

        saveImages(note.getId(), images);
        saveTags(note.getId(), tags, publish);

        if (publish) {
            TxAfterCommit.run(() -> {
                hotRankingService.updateNoteScore(note);
                feedInboxService.fanOutPublish(note);
            });
        }
        return noteAssembler.toDetailFromDb(note, authorId, false, false);
    }

    @Transactional
    public NoteDetailVO updateNote(Long noteId, Long actorId, NoteSaveRequest req) {
        Note existing = noteMapper.selectById(noteId);
        if (existing == null || NoteStatus.DELETED.name().equals(existing.getStatus())) {
            throw BusinessException.notFound("笔记不存在");
        }
        if (!existing.getAuthorId().equals(actorId)) {
            throw BusinessException.forbidden("仅作者本人可编辑笔记");
        }

        boolean publish = req.resolvePublishFlag();
        if (NoteStatus.HIDDEN.name().equals(existing.getStatus()) && publish) {
            throw BusinessException.forbidden("已下架笔记不可由作者重新发布，请联系管理员处理");
        }

        Channel channel = validateChannel(req.getChannelId());
        List<String> images = normalizeImages(req.getImageUrls(), publish);
        List<String> tags = normalizeTags(req.getTags());

        boolean wasPublished = NoteStatus.PUBLISHED.name().equals(existing.getStatus());
        String nextStatus;
        if (NoteStatus.HIDDEN.name().equals(existing.getStatus())) {
            nextStatus = NoteStatus.HIDDEN.name();
        } else {
            nextStatus = publish ? NoteStatus.PUBLISHED.name() : NoteStatus.DRAFT.name();
        }
        boolean willBePublished = NoteStatus.PUBLISHED.name().equals(nextStatus);

        existing.setChannelId(channel.getId());
        existing.setTitle(req.getTitle().trim());
        existing.setContent(req.getContent().trim());
        existing.setSpot(req.getSpot() != null && !req.getSpot().isBlank() ? req.getSpot().trim() : null);
        existing.setCoverUrl(images.isEmpty() ? null : images.get(0));
        existing.setStatus(nextStatus);
        if (willBePublished && existing.getPublishedAt() == null) {
            existing.setPublishedAt(TimeUtils.now());
        }
        existing.setUpdatedAt(TimeUtils.now());
        noteMapper.updateById(existing);

        noteImageMapper.delete(new LambdaQueryWrapper<NoteImage>().eq(NoteImage::getNoteId, noteId));
        saveImages(noteId, images);

        replaceTags(noteId, tags, wasPublished, willBePublished);

        TxAfterCommit.run(() -> {
            evictDetailCache(noteId);

            if (willBePublished) {
                hotRankingService.updateNoteScore(existing);
                if (!wasPublished) {
                    feedInboxService.fanOutPublish(existing);
                }
            } else {
                hotRankingService.removeNote(noteId);
                if (wasPublished) {
                    feedInboxService.removeNoteFromFollowersInbox(existing);
                }
            }
        });

        return noteAssembler.toDetailFromDb(existing, actorId, false, false);
    }

    @Transactional
    public void deleteNote(Long noteId, Long actorId, boolean isAdmin) {
        Note existing = noteMapper.selectById(noteId);
        if (existing == null || NoteStatus.DELETED.name().equals(existing.getStatus())) {
            throw BusinessException.notFound("笔记不存在");
        }
        if (!existing.getAuthorId().equals(actorId) && !isAdmin) {
            throw BusinessException.forbidden("无权删除该笔记");
        }

        boolean wasPublished = NoteStatus.PUBLISHED.name().equals(existing.getStatus());
        existing.setStatus(NoteStatus.DELETED.name());
        existing.setUpdatedAt(TimeUtils.now());
        noteMapper.updateById(existing);

        if (wasPublished) {
            decrementTagCountsForNote(noteId);
        }

        TxAfterCommit.run(() -> {
            evictDetailCache(noteId);
            hotRankingService.removeNote(noteId);
            feedInboxService.removeNoteFromFollowersInbox(existing);
        });
    }

    public NoteDetailVO getNoteDetail(Long noteId,
                                      Long viewerId,
                                      boolean isAdmin,
                                      String viewerKey,
                                      boolean bypassHeader) {
        boolean bypass = allowCacheBypass && bypassHeader;
        if (bypass) {
            return loadDetailDirectly(noteId, viewerId, isAdmin, viewerKey, false);
        }

        String cacheKey = RedisKeys.noteDetail(noteId);
        String cached = redisTemplate.opsForValue().get(cacheKey);
        if (cached != null) {
            if (NULL_SENTINEL.equals(cached)) {
                return handleNullCacheHit(noteId, viewerId, isAdmin);
            }
            return serveFromCachedJson(cached, noteId, viewerId, viewerKey);
        }

        // Cache miss -> mutex lock to prevent cache breakdown
        String lockKey = RedisKeys.noteDetailLock(noteId);
        String lockToken = UUID.randomUUID().toString();
        Boolean acquired = redisTemplate.opsForValue().setIfAbsent(lockKey, lockToken, Duration.ofSeconds(5));
        if (Boolean.TRUE.equals(acquired)) {
            try {
                String doubleCheck = redisTemplate.opsForValue().get(cacheKey);
                if (doubleCheck != null) {
                    if (NULL_SENTINEL.equals(doubleCheck)) {
                        return handleNullCacheHit(noteId, viewerId, isAdmin);
                    }
                    return serveFromCachedJson(doubleCheck, noteId, viewerId, viewerKey);
                }
                return rebuildDetailCache(noteId, viewerId, isAdmin, viewerKey);
            } finally {
                redisTemplate.execute(UNLOCK_SCRIPT, List.of(lockKey), lockToken);
            }
        }

        // Spin-wait briefly for lock holder to populate cache
        for (int i = 0; i < 6; i++) {
            try {
                Thread.sleep(40);
            } catch (InterruptedException ie) {
                Thread.currentThread().interrupt();
                break;
            }
            String retryVal = redisTemplate.opsForValue().get(cacheKey);
            if (retryVal != null) {
                if (NULL_SENTINEL.equals(retryVal)) {
                    return handleNullCacheHit(noteId, viewerId, isAdmin);
                }
                return serveFromCachedJson(retryVal, noteId, viewerId, viewerKey);
            }
        }
        return loadDetailDirectly(noteId, viewerId, isAdmin, viewerKey, false);
    }

    public PageResponse<NoteCardVO> getUserNotes(Long targetUserId,
                                                 String tab,
                                                 Long viewerId,
                                                 int page,
                                                 int size) {
        if (userMapper.selectById(targetUserId) == null) {
            throw BusinessException.notFound("用户不存在");
        }
        String normalizedTab = (tab == null || tab.isBlank()) ? "published" : tab.trim().toLowerCase();
        if ("drafts".equals(normalizedTab) || "bookmarks".equals(normalizedTab) || "hidden".equals(normalizedTab)) {
            if (viewerId == null) {
                throw BusinessException.unauthorized("请先登录");
            }
            if (!viewerId.equals(targetUserId)) {
                throw BusinessException.forbidden("仅本人可查看该列表");
            }
        } else if (!"published".equals(normalizedTab) && !"likes".equals(normalizedTab)) {
            throw BusinessException.badRequest("不支持的列表类型");
        }

        int safePage = Math.max(1, page);
        int safeSize = Math.max(1, Math.min(size, 50));
        int offset = (safePage - 1) * safeSize;

        long total = noteMapper.countUserNotes(targetUserId, normalizedTab);
        List<Note> rows = total > 0
                ? noteMapper.selectUserNotes(targetUserId, normalizedTab, offset, safeSize)
                : List.of();
        boolean includeReason = "hidden".equals(normalizedTab) && viewerId != null && viewerId.equals(targetUserId);
        List<NoteCardVO> items = noteAssembler.toCardList(rows, viewerId, includeReason);
        return new PageResponse<>(items, total, safePage, safeSize);
    }

    public void evictDetailCache(Long noteId) {
        if (noteId != null) {
            redisTemplate.delete(RedisKeys.noteDetail(noteId));
        }
    }

    private NoteDetailVO handleNullCacheHit(Long noteId, Long viewerId, boolean isAdmin) {
        if (viewerId == null) {
            throw BusinessException.notFound("笔记不存在或已下架");
        }
        Note note = noteMapper.selectById(noteId);
        if (note != null
                && !NoteStatus.DELETED.name().equals(note.getStatus())
                && (note.getAuthorId().equals(viewerId) || isAdmin)) {
            boolean followed = followService.isFollowing(viewerId, note.getAuthorId());
            return noteAssembler.toDetailFromDb(note, viewerId, isAdmin, followed);
        }
        throw BusinessException.notFound("笔记不存在或已下架");
    }

    private NoteDetailVO rebuildDetailCache(Long noteId, Long viewerId, boolean isAdmin, String viewerKey) {
        Note note = noteMapper.selectById(noteId);
        if (note == null || NoteStatus.DELETED.name().equals(note.getStatus())) {
            redisTemplate.opsForValue().set(RedisKeys.noteDetail(noteId), NULL_SENTINEL, NULL_TTL);
            throw BusinessException.notFound("笔记不存在");
        }
        if (!NoteStatus.PUBLISHED.name().equals(note.getStatus())) {
            redisTemplate.opsForValue().set(RedisKeys.noteDetail(noteId), NULL_SENTINEL, NULL_TTL);
            if (viewerId != null && (note.getAuthorId().equals(viewerId) || isAdmin)) {
                boolean followed = followService.isFollowing(viewerId, note.getAuthorId());
                return noteAssembler.toDetailFromDb(note, viewerId, isAdmin, followed);
            }
            throw BusinessException.notFound("笔记不存在或已下架");
        }

        boolean viewIncremented = recordQualifiedView(note, viewerKey);
        if (viewIncremented) {
            note.setViewCount((note.getViewCount() != null ? note.getViewCount() : 0) + 1);
            hotRankingService.updateNoteScore(note);
        }

        boolean followed = viewerId != null && followService.isFollowing(viewerId, note.getAuthorId());
        NoteDetailVO detail = noteAssembler.toDetailFromDb(note, viewerId, isAdmin, followed);
        writePublicDetailCache(noteId, detail);
        return detail;
    }

    private NoteDetailVO loadDetailDirectly(Long noteId,
                                            Long viewerId,
                                            boolean isAdmin,
                                            String viewerKey,
                                            boolean writeCache) {
        Note note = noteMapper.selectById(noteId);
        if (note == null || NoteStatus.DELETED.name().equals(note.getStatus())) {
            throw BusinessException.notFound("笔记不存在");
        }
        if (!NoteStatus.PUBLISHED.name().equals(note.getStatus())) {
            if (viewerId != null && (note.getAuthorId().equals(viewerId) || isAdmin)) {
                boolean followed = followService.isFollowing(viewerId, note.getAuthorId());
                return noteAssembler.toDetailFromDb(note, viewerId, isAdmin, followed);
            }
            throw BusinessException.notFound("笔记不存在或已下架");
        }
        if (recordQualifiedView(note, viewerKey)) {
            note.setViewCount((note.getViewCount() != null ? note.getViewCount() : 0) + 1);
            hotRankingService.updateNoteScore(note);
        }
        boolean followed = viewerId != null && followService.isFollowing(viewerId, note.getAuthorId());
        NoteDetailVO detail = noteAssembler.toDetailFromDb(note, viewerId, isAdmin, followed);
        if (writeCache) {
            writePublicDetailCache(noteId, detail);
        }
        return detail;
    }

    private NoteDetailVO serveFromCachedJson(String json, Long noteId, Long viewerId, String viewerKey) {
        try {
            NoteDetailVO cachedVo = objectMapper.readValue(json, NoteDetailVO.class);
            Note dummy = new Note();
            dummy.setId(cachedVo.getId());
            dummy.setStatus(cachedVo.getStatus());
            dummy.setLikeCount(cachedVo.getLikeCount());
            dummy.setBookmarkCount(cachedVo.getBookmarkCount());
            dummy.setCommentCount(cachedVo.getCommentCount());
            dummy.setViewCount(cachedVo.getViewCount());
            dummy.setPublishedAt(cachedVo.getPublishedAt());

            if (recordQualifiedView(dummy, viewerKey)) {
                int newViews = (cachedVo.getViewCount() != null ? cachedVo.getViewCount() : 0) + 1;
                cachedVo.setViewCount(newViews);
                dummy.setViewCount(newViews);
                hotRankingService.updateNoteScore(dummy);
                writePublicDetailCache(noteId, cachedVo);
            }

            cachedVo.setHotScore(hotRankingService.computeHotScore(dummy, TimeUtils.now()));
            if (viewerId != null) {
                cachedVo.setLiked(!noteLikeMapper.selectLikedNoteIds(viewerId, List.of(noteId)).isEmpty());
                cachedVo.setBookmarked(!noteBookmarkMapper.selectBookmarkedNoteIds(viewerId, List.of(noteId)).isEmpty());
                Long authorId = cachedVo.getAuthor() != null ? cachedVo.getAuthor().getId() : null;
                cachedVo.setAuthorFollowed(authorId != null && followService.isFollowing(viewerId, authorId));
            } else {
                cachedVo.setLiked(false);
                cachedVo.setBookmarked(false);
                cachedVo.setAuthorFollowed(false);
            }
            cachedVo.setTakedownReason(null);
            return cachedVo;
        } catch (Exception ex) {
            evictDetailCache(noteId);
            return loadDetailDirectly(noteId, viewerId, false, viewerKey, true);
        }
    }

    private void writePublicDetailCache(Long noteId, NoteDetailVO detail) {
        try {
            NoteDetailVO publicCopy = new NoteDetailVO();
            publicCopy.setId(detail.getId());
            publicCopy.setTitle(detail.getTitle());
            publicCopy.setContent(detail.getContent());
            publicCopy.setSpot(detail.getSpot());
            publicCopy.setCoverUrl(detail.getCoverUrl());
            publicCopy.setImages(detail.getImages());
            publicCopy.setStatus(detail.getStatus());
            publicCopy.setChannel(detail.getChannel());
            publicCopy.setChannelId(detail.getChannelId());
            publicCopy.setChannelName(detail.getChannelName());
            publicCopy.setChannelCode(detail.getChannelCode());
            publicCopy.setAuthor(detail.getAuthor());
            publicCopy.setTags(detail.getTags());
            publicCopy.setLikeCount(detail.getLikeCount());
            publicCopy.setBookmarkCount(detail.getBookmarkCount());
            publicCopy.setCommentCount(detail.getCommentCount());
            publicCopy.setViewCount(detail.getViewCount());
            publicCopy.setHotScore(detail.getHotScore());
            publicCopy.setPublishedAt(detail.getPublishedAt());
            publicCopy.setCreatedAt(detail.getCreatedAt());
            publicCopy.setUpdatedAt(detail.getUpdatedAt());

            String json = objectMapper.writeValueAsString(publicCopy);
            long jitterSeconds = ThreadLocalRandom.current().nextLong(0, 301);
            Duration ttl = Duration.ofSeconds(1800 + jitterSeconds);
            redisTemplate.opsForValue().set(RedisKeys.noteDetail(noteId), json, ttl);
        } catch (Exception ignored) {
        }
    }

    private boolean recordQualifiedView(Note note, String viewerKey) {
        if (viewerKey == null || viewerKey.isBlank() || !NoteStatus.PUBLISHED.name().equals(note.getStatus())) {
            return false;
        }
        String dedupKey = RedisKeys.noteViewDedup(note.getId(), viewerKey);
        Boolean first = redisTemplate.opsForValue().setIfAbsent(dedupKey, "1", VIEW_DEDUP_TTL);
        if (Boolean.TRUE.equals(first)) {
            noteMapper.incrementViewCount(note.getId());
            return true;
        }
        return false;
    }

    private Channel validateChannel(Long channelId) {
        Channel channel = channelMapper.selectById(channelId);
        if (channel == null || !Boolean.TRUE.equals(channel.getEnabled())) {
            throw BusinessException.badRequest("所选频道不存在或已停用");
        }
        return channel;
    }

    private List<String> normalizeImages(List<String> imageUrls, boolean publish) {
        List<String> cleaned = new ArrayList<>();
        if (imageUrls != null) {
            for (String url : imageUrls) {
                if (url != null && !url.isBlank()) {
                    cleaned.add(url.trim());
                }
            }
        }
        if (publish && cleaned.isEmpty()) {
            throw BusinessException.badRequest("发布笔记至少需要上传 1 张配图");
        }
        if (cleaned.size() > 6) {
            throw BusinessException.badRequest("每篇笔记最多上传 6 张配图");
        }
        return cleaned;
    }

    private List<String> normalizeTags(List<String> rawTags) {
        Set<String> set = new LinkedHashSet<>();
        if (rawTags != null) {
            for (String t : rawTags) {
                if (t != null && !t.isBlank()) {
                    String trimmed = t.trim();
                    if (trimmed.length() > 40) {
                        trimmed = trimmed.substring(0, 40);
                    }
                    set.add(trimmed);
                }
            }
        }
        return new ArrayList<>(set);
    }

    private void saveImages(Long noteId, List<String> images) {
        for (int i = 0; i < images.size(); i++) {
            NoteImage img = new NoteImage();
            img.setNoteId(noteId);
            img.setImageUrl(images.get(i));
            img.setSortOrder(i);
            noteImageMapper.insert(img);
        }
    }

    private void saveTags(Long noteId, List<String> tagNames, boolean incrementUseCount) {
        for (String name : tagNames) {
            Tag tag = tagMapper.selectOne(new LambdaQueryWrapper<Tag>().eq(Tag::getName, name));
            if (tag == null) {
                tag = new Tag();
                tag.setName(name);
                tag.setUseCount(incrementUseCount ? 1 : 0);
                tagMapper.insert(tag);
            } else if (incrementUseCount) {
                tagMapper.incrementUseCount(tag.getId(), 1);
            }
            NoteTag nt = new NoteTag();
            nt.setNoteId(noteId);
            nt.setTagId(tag.getId());
            noteTagMapper.insert(nt);
        }
    }

    private void replaceTags(Long noteId, List<String> newTags, boolean wasPublished, boolean willBePublished) {
        if (wasPublished) {
            decrementTagCountsForNote(noteId);
        }
        noteTagMapper.delete(new LambdaQueryWrapper<NoteTag>().eq(NoteTag::getNoteId, noteId));
        saveTags(noteId, newTags, willBePublished);
    }

    private void decrementTagCountsForNote(Long noteId) {
        List<NoteTag> existingLinks = noteTagMapper.selectList(
                new LambdaQueryWrapper<NoteTag>().eq(NoteTag::getNoteId, noteId));
        for (NoteTag nt : existingLinks) {
            tagMapper.incrementUseCount(nt.getTagId(), -1);
        }
    }

    private CursorPoint parseCursor(String cursor) {
        if (cursor == null || cursor.isBlank()) {
            return null;
        }
        String[] parts = cursor.trim().split("_");
        if (parts.length != 2) {
            throw BusinessException.badRequest("游标格式无效");
        }
        try {
            long epochMs = Long.parseLong(parts[0]);
            long id = Long.parseLong(parts[1]);
            return new CursorPoint(TimeUtils.fromEpochMilli(epochMs), id);
        } catch (NumberFormatException ex) {
            throw BusinessException.badRequest("游标格式无效");
        }
    }

    private String formatCursor(LocalDateTime publishedAt, Long id) {
        return TimeUtils.toEpochMilli(publishedAt) + "_" + id;
    }

    private record CursorPoint(LocalDateTime time, long id) {}
}
