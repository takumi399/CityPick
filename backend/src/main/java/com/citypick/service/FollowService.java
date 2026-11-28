package com.citypick.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.citypick.common.BusinessException;
import com.citypick.common.PageResponse;
import com.citypick.common.TimeUtils;
import com.citypick.domain.entity.Note;
import com.citypick.domain.entity.User;
import com.citypick.domain.entity.UserFollow;
import com.citypick.domain.enums.NoteStatus;
import com.citypick.domain.vo.FollowResultVO;
import com.citypick.domain.vo.UserProfileVO;
import com.citypick.domain.vo.UserSummaryVO;
import com.citypick.infra.RedisKeys;
import com.citypick.mapper.NoteMapper;
import com.citypick.mapper.UserFollowMapper;
import com.citypick.mapper.UserMapper;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class FollowService {

    private static final Duration FOLLOWING_SET_TTL = Duration.ofDays(7);

    private final UserMapper userMapper;
    private final UserFollowMapper userFollowMapper;
    private final NoteMapper noteMapper;
    private final FeedInboxService feedInboxService;
    private final StringRedisTemplate redisTemplate;

    public FollowService(UserMapper userMapper,
                         UserFollowMapper userFollowMapper,
                         NoteMapper noteMapper,
                         FeedInboxService feedInboxService,
                         StringRedisTemplate redisTemplate) {
        this.userMapper = userMapper;
        this.userFollowMapper = userFollowMapper;
        this.noteMapper = noteMapper;
        this.feedInboxService = feedInboxService;
        this.redisTemplate = redisTemplate;
    }

    @Transactional
    public FollowResultVO follow(Long followerId, Long followeeId) {
        if (followerId.equals(followeeId)) {
            throw BusinessException.badRequest("不能关注自己");
        }
        User target = userMapper.selectById(followeeId);
        if (target == null) {
            throw BusinessException.notFound("用户不存在");
        }

        userFollowMapper.insertIgnore(followerId, followeeId, TimeUtils.now());
        ensureFollowingSetInitialized(followerId);
        redisTemplate.opsForSet().add(RedisKeys.userFollowing(followerId), String.valueOf(followeeId));
        redisTemplate.expire(RedisKeys.userFollowing(followerId), FOLLOWING_SET_TTL);
        redisTemplate.expire(RedisKeys.userFollowingReady(followerId), FOLLOWING_SET_TTL);

        // 重建或刷新关注流收件箱，保证新关注作者近期内容立即可见
        feedInboxService.rebuildInbox(followerId);

        long followerCount = countFollowers(followeeId);
        long followingCount = countFollowing(followeeId);
        return new FollowResultVO(true, followerCount, followingCount);
    }

    @Transactional
    public FollowResultVO unfollow(Long followerId, Long followeeId) {
        if (followerId.equals(followeeId)) {
            throw BusinessException.badRequest("不能对自身执行取消关注");
        }
        User target = userMapper.selectById(followeeId);
        if (target == null) {
            throw BusinessException.notFound("用户不存在");
        }

        userFollowMapper.deleteByPair(followerId, followeeId);
        ensureFollowingSetInitialized(followerId);
        redisTemplate.opsForSet().remove(RedisKeys.userFollowing(followerId), String.valueOf(followeeId));

        // 删除缓存让下次读取从 MySQL 重建干净列表（读取侧也会实时过滤已取关作者）
        feedInboxService.evictInbox(followerId);

        long followerCount = countFollowers(followeeId);
        long followingCount = countFollowing(followeeId);
        return new FollowResultVO(false, followerCount, followingCount);
    }

    public UserProfileVO getUserProfile(Long targetUserId, Long viewerId) {
        User user = userMapper.selectById(targetUserId);
        if (user == null) {
            throw BusinessException.notFound("用户不存在");
        }

        UserProfileVO vo = new UserProfileVO();
        vo.setUser(AuthService.toSummary(user));

        Long publishedCount = noteMapper.selectCount(
                new LambdaQueryWrapper<Note>()
                        .eq(Note::getAuthorId, targetUserId)
                        .eq(Note::getStatus, NoteStatus.PUBLISHED.name())
        );
        vo.setPublishedNoteCount(publishedCount != null ? publishedCount : 0L);
        vo.setFollowingCount(countFollowing(targetUserId));
        vo.setFollowerCount(countFollowers(targetUserId));
        vo.setReceivedLikeCount(noteMapper.sumLikesReceivedByAuthor(targetUserId));

        if (viewerId != null && !viewerId.equals(targetUserId)) {
            vo.setFollowedByMe(isFollowing(viewerId, targetUserId));
            List<Long> mutualIds = getMutualFollowingIds(viewerId, targetUserId);
            vo.setMutualFollowingCount(mutualIds.size());
            List<Long> previewIds = mutualIds.stream().limit(5).toList();
            vo.setMutualFollowingPreview(loadUserSummaries(previewIds, viewerId));
        } else {
            vo.setFollowedByMe(false);
            vo.setMutualFollowingCount(0L);
            vo.setMutualFollowingPreview(List.of());
        }
        return vo;
    }

    public PageResponse<UserSummaryVO> getFollowingList(Long userId, Long viewerId, int page, int size) {
        ensureUserExists(userId);
        int safePage = Math.max(1, page);
        int safeSize = Math.max(1, Math.min(size, 50));
        long total = countFollowing(userId);
        if (total == 0) {
            return new PageResponse<>(List.of(), 0, safePage, safeSize);
        }
        int offset = (safePage - 1) * safeSize;
        List<Long> ids = userFollowMapper.selectFolloweeIdsPage(userId, offset, safeSize);
        return new PageResponse<>(loadUserSummaries(ids, viewerId), total, safePage, safeSize);
    }

    public PageResponse<UserSummaryVO> getFollowersList(Long userId, Long viewerId, int page, int size) {
        ensureUserExists(userId);
        int safePage = Math.max(1, page);
        int safeSize = Math.max(1, Math.min(size, 50));
        long total = countFollowers(userId);
        if (total == 0) {
            return new PageResponse<>(List.of(), 0, safePage, safeSize);
        }
        int offset = (safePage - 1) * safeSize;
        List<Long> ids = userFollowMapper.selectFollowerIdsPage(userId, offset, safeSize);
        return new PageResponse<>(loadUserSummaries(ids, viewerId), total, safePage, safeSize);
    }

    public PageResponse<UserSummaryVO> getMutualFollowingList(Long targetUserId, Long viewerId, int page, int size) {
        ensureUserExists(targetUserId);
        int safePage = Math.max(1, page);
        int safeSize = Math.max(1, Math.min(size, 50));
        if (viewerId == null || viewerId.equals(targetUserId)) {
            return new PageResponse<>(List.of(), 0, safePage, safeSize);
        }
        List<Long> mutualIds = getMutualFollowingIds(viewerId, targetUserId);
        long total = mutualIds.size();
        int fromIndex = Math.min((safePage - 1) * safeSize, mutualIds.size());
        int toIndex = Math.min(fromIndex + safeSize, mutualIds.size());
        List<Long> slice = mutualIds.subList(fromIndex, toIndex);
        return new PageResponse<>(loadUserSummaries(slice, viewerId), total, safePage, safeSize);
    }

    public List<Long> getMutualFollowingIds(Long userA, Long userB) {
        if (userA == null || userB == null || userA.equals(userB)) {
            return List.of();
        }
        ensureFollowingSetInitialized(userA);
        ensureFollowingSetInitialized(userB);
        Set<String> intersect = redisTemplate.opsForSet()
                .intersect(RedisKeys.userFollowing(userA), RedisKeys.userFollowing(userB));
        if (intersect == null || intersect.isEmpty()) {
            return List.of();
        }
        return intersect.stream()
                .map(Long::parseLong)
                .sorted()
                .toList();
    }

    public void ensureFollowingSetInitialized(Long userId) {
        String readyKey = RedisKeys.userFollowingReady(userId);
        if (Boolean.TRUE.equals(redisTemplate.hasKey(readyKey))) {
            return;
        }
        String setKey = RedisKeys.userFollowing(userId);
        redisTemplate.delete(setKey);
        List<Long> followeeIds = userFollowMapper.selectFolloweeIds(userId);
        if (!followeeIds.isEmpty()) {
            String[] members = followeeIds.stream().map(String::valueOf).toArray(String[]::new);
            redisTemplate.opsForSet().add(setKey, members);
            redisTemplate.expire(setKey, FOLLOWING_SET_TTL);
        }
        redisTemplate.opsForValue().set(readyKey, "1", FOLLOWING_SET_TTL);
    }

    public boolean isFollowing(Long followerId, Long followeeId) {
        if (followerId == null || followeeId == null || followerId.equals(followeeId)) {
            return false;
        }
        Long cnt = userFollowMapper.selectCount(
                new LambdaQueryWrapper<UserFollow>()
                        .eq(UserFollow::getFollowerId, followerId)
                        .eq(UserFollow::getFolloweeId, followeeId)
        );
        return cnt != null && cnt > 0;
    }

    public long countFollowing(Long userId) {
        Long cnt = userFollowMapper.selectCount(
                new LambdaQueryWrapper<UserFollow>().eq(UserFollow::getFollowerId, userId));
        return cnt != null ? cnt : 0L;
    }

    public long countFollowers(Long userId) {
        Long cnt = userFollowMapper.selectCount(
                new LambdaQueryWrapper<UserFollow>().eq(UserFollow::getFolloweeId, userId));
        return cnt != null ? cnt : 0L;
    }

    private void ensureUserExists(Long userId) {
        if (userMapper.selectById(userId) == null) {
            throw BusinessException.notFound("用户不存在");
        }
    }

    private List<UserSummaryVO> loadUserSummaries(List<Long> userIds, Long viewerId) {
        if (userIds == null || userIds.isEmpty()) {
            return List.of();
        }
        List<User> users = userMapper.selectBatchIds(userIds);
        Map<Long, User> userMap = new HashMap<>();
        for (User u : users) {
            userMap.put(u.getId(), u);
        }
        Set<Long> viewerFollowing = viewerId != null
                ? new HashSet<>(userFollowMapper.selectFolloweeIds(viewerId))
                : Collections.emptySet();

        List<UserSummaryVO> result = new ArrayList<>();
        for (Long id : userIds) {
            User u = userMap.get(id);
            if (u != null) {
                UserSummaryVO vo = AuthService.toSummary(u);
                vo.setFollowedByMe(viewerId != null && viewerFollowing.contains(id));
                result.add(vo);
            }
        }
        return result;
    }
}
