package com.citypick.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.citypick.common.TimeUtils;
import com.citypick.domain.entity.Note;
import com.citypick.domain.enums.NoteStatus;
import com.citypick.infra.RedisKeys;
import com.citypick.mapper.NoteMapper;
import org.springframework.data.redis.core.DefaultTypedTuple;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ZSetOperations;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Service
public class HotRankingService {

    private final NoteMapper noteMapper;
    private final StringRedisTemplate redisTemplate;

    public HotRankingService(NoteMapper noteMapper, StringRedisTemplate redisTemplate) {
        this.noteMapper = noteMapper;
        this.redisTemplate = redisTemplate;
    }

    public double computeHotScore(Note note, LocalDateTime now) {
        if (note == null || note.getPublishedAt() == null) {
            return 0.0;
        }
        long seconds = Math.max(0L, Duration.between(note.getPublishedAt(), now).getSeconds());
        double ageHours = seconds / 3600.0;
        double interactions = (safeInt(note.getLikeCount()) * 3.0)
                + (safeInt(note.getBookmarkCount()) * 4.0)
                + (safeInt(note.getCommentCount()) * 5.0)
                + (safeInt(note.getViewCount()) * 0.2)
                + 1.0;
        double score = interactions / Math.pow(ageHours + 2.0, 1.2);
        return Math.round(score * 100.0) / 100.0;
    }

    public double updateNoteScore(Note note) {
        if (note == null || note.getId() == null) {
            return 0.0;
        }
        LocalDateTime now = TimeUtils.now();
        LocalDateTime cutoff = now.minusDays(7);
        if (!NoteStatus.PUBLISHED.name().equals(note.getStatus())
                || note.getPublishedAt() == null
                || note.getPublishedAt().isBefore(cutoff)) {
            removeNote(note.getId());
            return 0.0;
        }
        double score = computeHotScore(note, now);
        redisTemplate.opsForZSet().add(RedisKeys.HOT_NOTES_7D, String.valueOf(note.getId()), score);
        return score;
    }

    public void removeNote(Long noteId) {
        if (noteId != null) {
            redisTemplate.opsForZSet().remove(RedisKeys.HOT_NOTES_7D, String.valueOf(noteId));
        }
    }

    @Scheduled(fixedRate = 600_000)
    public void recomputeHotRanking() {
        LocalDateTime now = TimeUtils.now();
        LocalDateTime cutoff = now.minusDays(7);
        List<Note> recentNotes = noteMapper.selectList(
                new LambdaQueryWrapper<Note>()
                        .eq(Note::getStatus, NoteStatus.PUBLISHED.name())
                        .ge(Note::getPublishedAt, cutoff)
        );

        Set<ZSetOperations.TypedTuple<String>> tuples = new HashSet<>();
        Set<String> validIds = new HashSet<>();
        for (Note note : recentNotes) {
            String member = String.valueOf(note.getId());
            validIds.add(member);
            tuples.add(new DefaultTypedTuple<>(member, computeHotScore(note, now)));
        }

        if (!tuples.isEmpty()) {
            redisTemplate.opsForZSet().add(RedisKeys.HOT_NOTES_7D, tuples);
        }

        Set<String> existingMembers = redisTemplate.opsForZSet().range(RedisKeys.HOT_NOTES_7D, 0, -1);
        if (existingMembers != null && !existingMembers.isEmpty()) {
            List<String> stale = existingMembers.stream()
                    .filter(m -> !validIds.contains(m))
                    .toList();
            if (!stale.isEmpty()) {
                redisTemplate.opsForZSet().remove(RedisKeys.HOT_NOTES_7D, stale.toArray());
            }
        }
    }

    public Set<ZSetOperations.TypedTuple<String>> getTopRanked(int limit) {
        Set<ZSetOperations.TypedTuple<String>> tuples =
                redisTemplate.opsForZSet().reverseRangeWithScores(RedisKeys.HOT_NOTES_7D, 0, limit - 1);
        if (tuples == null || tuples.isEmpty()) {
            recomputeHotRanking();
            tuples = redisTemplate.opsForZSet().reverseRangeWithScores(RedisKeys.HOT_NOTES_7D, 0, limit - 1);
        }
        return tuples;
    }

    private int safeInt(Integer value) {
        return value != null ? value : 0;
    }
}
