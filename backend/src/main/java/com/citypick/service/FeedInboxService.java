package com.citypick.service;

import com.citypick.common.TimeUtils;
import com.citypick.domain.entity.Note;
import com.citypick.domain.enums.NoteStatus;
import com.citypick.infra.RedisKeys;
import com.citypick.mapper.NoteMapper;
import com.citypick.mapper.UserFollowMapper;
import org.springframework.data.redis.core.DefaultTypedTuple;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ZSetOperations;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Service
public class FeedInboxService {

    public static final int MAX_INBOX_SIZE = 200;
    private static final Duration INBOX_TTL = Duration.ofDays(7);

    private final StringRedisTemplate redisTemplate;
    private final UserFollowMapper userFollowMapper;
    private final NoteMapper noteMapper;

    public FeedInboxService(StringRedisTemplate redisTemplate,
                            UserFollowMapper userFollowMapper,
                            NoteMapper noteMapper) {
        this.redisTemplate = redisTemplate;
        this.userFollowMapper = userFollowMapper;
        this.noteMapper = noteMapper;
    }

    public void fanOutPublish(Note note) {
        if (note == null || !NoteStatus.PUBLISHED.name().equals(note.getStatus()) || note.getPublishedAt() == null) {
            return;
        }
        List<Long> followerIds = userFollowMapper.selectFollowerIds(note.getAuthorId());
        if (followerIds.isEmpty()) {
            return;
        }
        double score = TimeUtils.toEpochMilli(note.getPublishedAt());
        String member = String.valueOf(note.getId());

        for (Long followerId : followerIds) {
            String inboxKey = RedisKeys.feedInbox(followerId);
            if (Boolean.TRUE.equals(redisTemplate.hasKey(inboxKey))) {
                redisTemplate.opsForZSet().add(inboxKey, member, score);
                trimInbox(inboxKey);
                redisTemplate.expire(inboxKey, INBOX_TTL);
            } else {
                rebuildInbox(followerId);
            }
        }
    }

    public void removeNoteFromFollowersInbox(Note note) {
        if (note == null || note.getId() == null) {
            return;
        }
        List<Long> followerIds = userFollowMapper.selectFollowerIds(note.getAuthorId());
        String member = String.valueOf(note.getId());
        for (Long followerId : followerIds) {
            String inboxKey = RedisKeys.feedInbox(followerId);
            if (Boolean.TRUE.equals(redisTemplate.hasKey(inboxKey))) {
                redisTemplate.opsForZSet().remove(inboxKey, member);
            }
        }
    }

    public void evictInbox(Long userId) {
        redisTemplate.delete(RedisKeys.feedInbox(userId));
    }

    public void rebuildInbox(Long userId) {
        String inboxKey = RedisKeys.feedInbox(userId);
        redisTemplate.delete(inboxKey);
        List<Note> notes = noteMapper.selectFollowingInboxSeed(userId, MAX_INBOX_SIZE);
        if (notes.isEmpty()) {
            return;
        }
        Set<ZSetOperations.TypedTuple<String>> tuples = new HashSet<>();
        for (Note n : notes) {
            if (n.getPublishedAt() != null) {
                tuples.add(new DefaultTypedTuple<>(
                        String.valueOf(n.getId()),
                        (double) TimeUtils.toEpochMilli(n.getPublishedAt())
                ));
            }
        }
        if (!tuples.isEmpty()) {
            redisTemplate.opsForZSet().add(inboxKey, tuples);
            trimInbox(inboxKey);
            redisTemplate.expire(inboxKey, INBOX_TTL);
        }
    }

    private void trimInbox(String inboxKey) {
        Long size = redisTemplate.opsForZSet().zCard(inboxKey);
        if (size != null && size > MAX_INBOX_SIZE) {
            redisTemplate.opsForZSet().removeRange(inboxKey, 0, size - MAX_INBOX_SIZE - 1);
        }
    }
}
