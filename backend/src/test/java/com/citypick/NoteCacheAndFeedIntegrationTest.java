package com.citypick;

import com.citypick.domain.entity.Channel;
import com.citypick.domain.entity.User;
import com.citypick.domain.enums.UserRole;
import com.citypick.infra.RedisKeys;
import com.citypick.mapper.NoteMapper;
import com.citypick.service.InteractionService;
import com.citypick.support.BaseIntegrationTest;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class NoteCacheAndFeedIntegrationTest extends BaseIntegrationTest {

    @Autowired
    private InteractionService interactionService;

    @Autowired
    private NoteMapper noteMapper;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Test
    void cacheAsideHitNullCacheMutexAndEvictOnUpdate() throws Exception {
        User author = createUser("cache_author", "city1234", UserRole.MEMBER);
        Channel cafe = createChannel("独立咖啡", "cafe", 1);
        String token = tokenFor(author);

        Long noteId = createPublishedNoteViaApi(
                token, cafe.getId(),
                "原始咖啡馆标题", "手冲很稳", "永康路", List.of("手冲")
        );

        // 1. Null-cache penetration protection for non-existent note
        mockMvc.perform(get("/api/notes/999999"))
                .andExpect(status().isNotFound());
        assertThat(redisTemplate.opsForValue().get(RedisKeys.noteDetail(999999L))).isEqualTo("__NULL__");
        mockMvc.perform(get("/api/notes/999999"))
                .andExpect(status().isNotFound());

        // 2. First GET builds Redis detail cache
        mockMvc.perform(get("/api/notes/" + noteId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.title").value("原始咖啡馆标题"));
        assertThat(redisTemplate.hasKey(RedisKeys.noteDetail(noteId))).isTrue();

        // Modify DB directly without evicting Redis -> subsequent GET hits Redis cache (still old title)
        jdbcTemplate.update("UPDATE notes SET title = ? WHERE id = ?", "DB直接改标题", noteId);
        mockMvc.perform(get("/api/notes/" + noteId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.title").value("原始咖啡馆标题"));

        // Bypass header reads DB directly
        mockMvc.perform(get("/api/notes/" + noteId)
                        .header("X-Benchmark-Bypass-Cache", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.title").value("DB直接改标题"));

        // 3. Evict cache & verify mutex breakdown protection under concurrent cold reads
        redisTemplate.delete(RedisKeys.noteDetail(noteId));
        int threads = 8;
        try (ExecutorService pool = Executors.newFixedThreadPool(threads)) {
            CountDownLatch ready = new CountDownLatch(threads);
            CountDownLatch start = new CountDownLatch(1);
            List<Future<Integer>> futures = new ArrayList<>();
            for (int i = 0; i < threads; i++) {
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    start.await();
                    return mockMvc.perform(get("/api/notes/" + noteId))
                            .andReturn().getResponse().getStatus();
                }));
            }
            ready.await();
            start.countDown();
            for (Future<Integer> f : futures) {
                assertThat(f.get()).isEqualTo(200);
            }
        }
        assertThat(redisTemplate.hasKey(RedisKeys.noteDetail(noteId))).isTrue();

        // 4. PUT /api/notes/{id} updates note and evicts cache -> next GET reflects new title
        Map<String, Object> updateBody = Map.of(
                "title", "编辑后的新标题",
                "content", "更新后正文",
                "channelId", cafe.getId(),
                "spot", "静安·永康路",
                "tags", List.of("日光窗边"),
                "imageUrls", List.of("/uploads/seed/note-01.jpg"),
                "publish", true
        );
        mockMvc.perform(put("/api/notes/" + noteId)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(updateBody)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.title").value("编辑后的新标题"));

        assertThat(redisTemplate.hasKey(RedisKeys.noteDetail(noteId))).isFalse();

        mockMvc.perform(get("/api/notes/" + noteId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.title").value("编辑后的新标题"));
    }

    @Test
    void discoverCursorPaginationHasNoDuplicatesOrGaps() throws Exception {
        User author = createUser("feed_author", "city1234", UserRole.MEMBER);
        Channel cafe = createChannel("独立咖啡", "cafe", 1);
        Channel book = createChannel("静谧书店", "bookstore", 2);
        String token = tokenFor(author);

        List<Long> createdIds = new ArrayList<>();
        for (int i = 1; i <= 7; i++) {
            Channel ch = (i % 2 == 0) ? book : cafe;
            Long id = createPublishedNoteViaApi(
                    token, ch.getId(),
                    "探店第" + i + "篇", "实地体验记录" + i, "静安区" + i + "号",
                    List.of(i % 2 == 0 ? "安静阅读" : "日光窗边")
            );
            createdIds.add(id);
            Thread.sleep(15);
        }

        List<Long> collected = new ArrayList<>();
        String cursor = null;
        int pages = 0;
        while (true) {
            pages++;
            var req = get("/api/notes/discover").param("limit", "3");
            if (cursor != null) {
                req.param("cursor", cursor);
            }
            MvcResult res = mockMvc.perform(req)
                    .andExpect(status().isOk())
                    .andReturn();
            JsonNode data = objectMapper.readTree(res.getResponse().getContentAsString()).path("data");
            for (JsonNode item : data.path("items")) {
                collected.add(item.path("id").asLong());
            }
            if (!data.path("hasMore").asBoolean()) {
                break;
            }
            cursor = data.path("nextCursor").asText();
            assertThat(cursor).isNotBlank();
        }

        assertThat(pages).isEqualTo(3);
        assertThat(collected).hasSize(7);
        Set<Long> unique = new HashSet<>(collected);
        assertThat(unique).containsExactlyInAnyOrderElementsOf(createdIds);

        // Filter by channelId + tag
        mockMvc.perform(get("/api/notes/discover")
                        .param("channelId", String.valueOf(book.getId()))
                        .param("tag", "安静阅读"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items.length()").value(3));
    }

    @Test
    void txAfterCommitSkipsRedisEvictionAndRankingUpdateOnRollback() throws Exception {
        User author = createUser("tx_author", "city1234", UserRole.MEMBER);
        User liker = createUser("tx_liker", "city1234", UserRole.MEMBER);
        Channel cafe = createChannel("独立咖啡", "cafe", 1);
        String authorToken = tokenFor(author);

        Long noteId = createPublishedNoteViaApi(
                authorToken, cafe.getId(),
                "事务回滚测试笔记", "正文内容", "安福路", List.of("咖啡")
        );

        // Warm detail cache and capture baseline hot score
        mockMvc.perform(get("/api/notes/" + noteId))
                .andExpect(status().isOk());
        String detailKey = RedisKeys.noteDetail(noteId);
        assertThat(redisTemplate.hasKey(detailKey)).isTrue();
        Double initialHotScore = redisTemplate.opsForZSet().score(RedisKeys.HOT_NOTES_7D, String.valueOf(noteId));
        assertThat(initialHotScore).isNotNull();

        // Execute likeNote inside a transaction that rolls back -> Redis cache and score must remain untouched
        transactionTemplate.executeWithoutResult(status -> {
            interactionService.likeNote(noteId, liker.getId());
            assertThat(redisTemplate.hasKey(detailKey)).isTrue();
            status.setRollbackOnly();
        });

        assertThat(redisTemplate.hasKey(detailKey)).isTrue();
        assertThat(redisTemplate.opsForZSet().score(RedisKeys.HOT_NOTES_7D, String.valueOf(noteId)))
                .isEqualTo(initialHotScore);
        assertThat(noteMapper.selectById(noteId).getLikeCount()).isZero();

        // Execute likeNote in a committed transaction -> Redis cache is evicted and score increases
        interactionService.likeNote(noteId, liker.getId());
        assertThat(redisTemplate.hasKey(detailKey)).isFalse();
        assertThat(redisTemplate.opsForZSet().score(RedisKeys.HOT_NOTES_7D, String.valueOf(noteId)))
                .isGreaterThan(initialHotScore);
        assertThat(noteMapper.selectById(noteId).getLikeCount()).isEqualTo(1);
    }
}
