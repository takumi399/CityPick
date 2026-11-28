package com.citypick;

import com.citypick.domain.entity.Channel;
import com.citypick.domain.entity.Note;
import com.citypick.domain.entity.User;
import com.citypick.domain.enums.UserRole;
import com.citypick.mapper.NoteMapper;
import com.citypick.support.BaseIntegrationTest;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class InteractionAndCommentIntegrationTest extends BaseIntegrationTest {

    @Autowired
    private NoteMapper noteMapper;

    @Test
    void likeAndBookmarkAreIdempotentAndSafeUnderConcurrency() throws Exception {
        User author = createUser("author1", "city1234", UserRole.MEMBER);
        User liker = createUser("liker1", "city1234", UserRole.MEMBER);
        Channel cafe = createChannel("独立咖啡", "cafe", 1);

        Long noteId = createPublishedNoteViaApi(
                tokenFor(author), cafe.getId(),
                "并发点赞测试笔记", "咖啡不错", "永康路", List.of("咖啡")
        );
        String likerToken = tokenFor(liker);

        // Concurrent 8 likes from the SAME user -> likeCount must be 1
        int threads = 8;
        try (ExecutorService pool = Executors.newFixedThreadPool(threads)) {
            CountDownLatch ready = new CountDownLatch(threads);
            CountDownLatch start = new CountDownLatch(1);
            List<Future<Integer>> futures = new ArrayList<>();
            for (int i = 0; i < threads; i++) {
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    start.await();
                    return mockMvc.perform(post("/api/notes/" + noteId + "/like")
                                    .header("Authorization", "Bearer " + likerToken))
                            .andReturn().getResponse().getStatus();
                }));
            }
            ready.await();
            start.countDown();
            for (Future<Integer> f : futures) {
                assertThat(f.get()).isEqualTo(200);
            }
        }

        Note afterLikes = noteMapper.selectById(noteId);
        assertThat(afterLikes.getLikeCount()).isEqualTo(1);

        // Concurrent 8 bookmarks from the SAME user -> bookmarkCount must be 1
        try (ExecutorService pool = Executors.newFixedThreadPool(threads)) {
            CountDownLatch ready = new CountDownLatch(threads);
            CountDownLatch start = new CountDownLatch(1);
            List<Future<Integer>> futures = new ArrayList<>();
            for (int i = 0; i < threads; i++) {
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    start.await();
                    return mockMvc.perform(post("/api/notes/" + noteId + "/bookmark")
                                    .header("Authorization", "Bearer " + likerToken))
                            .andReturn().getResponse().getStatus();
                }));
            }
            ready.await();
            start.countDown();
            for (Future<Integer> f : futures) {
                assertThat(f.get()).isEqualTo(200);
            }
        }

        Note afterBookmarks = noteMapper.selectById(noteId);
        assertThat(afterBookmarks.getBookmarkCount()).isEqualTo(1);

        // Idempotent unlike twice -> likeCount == 0
        mockMvc.perform(delete("/api/notes/" + noteId + "/like")
                        .header("Authorization", "Bearer " + likerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.liked").value(false))
                .andExpect(jsonPath("$.data.likeCount").value(0));

        mockMvc.perform(delete("/api/notes/" + noteId + "/like")
                        .header("Authorization", "Bearer " + likerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.likeCount").value(0));

        // Idempotent unbookmark twice -> bookmarkCount == 0
        mockMvc.perform(delete("/api/notes/" + noteId + "/bookmark")
                        .header("Authorization", "Bearer " + likerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.bookmarked").value(false))
                .andExpect(jsonPath("$.data.bookmarkCount").value(0));
    }

    @Test
    void deletingRootCommentCascadeSoftDeletesRepliesAndRecomputesCount() throws Exception {
        User author = createUser("note_author", "city1234", UserRole.MEMBER);
        User commenter = createUser("commenter", "city1234", UserRole.MEMBER);
        Channel cafe = createChannel("独立咖啡", "cafe", 1);

        String authorToken = tokenFor(author);
        String commenterToken = tokenFor(commenter);

        Long noteId = createPublishedNoteViaApi(
                authorToken, cafe.getId(),
                "两级评论测试", "环境很安静", "愚园路", List.of("安静")
        );

        // 1. Create root comment
        MvcResult rootRes = mockMvc.perform(post("/api/notes/" + noteId + "/comments")
                        .header("Authorization", "Bearer " + commenterToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("content", "一级评论内容"))))
                .andExpect(status().isOk())
                .andReturn();
        Long rootId = objectMapper.readTree(rootRes.getResponse().getContentAsString())
                .path("data").path("id").asLong();

        // 2. Create two level-2 replies under rootId
        MvcResult reply1Res = mockMvc.perform(post("/api/notes/" + noteId + "/comments")
                        .header("Authorization", "Bearer " + authorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "content", "作者回复一",
                                "rootId", rootId,
                                "replyToUserId", commenter.getId()
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        Long reply1Id = objectMapper.readTree(reply1Res.getResponse().getContentAsString())
                .path("data").path("id").asLong();

        mockMvc.perform(post("/api/notes/" + noteId + "/comments")
                        .header("Authorization", "Bearer " + commenterToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "content", "评论者回复二",
                                "rootId", rootId,
                                "replyToUserId", author.getId()
                        ))))
                .andExpect(status().isOk());

        // 3. Reject 3rd-level nesting -> 400
        mockMvc.perform(post("/api/notes/" + noteId + "/comments")
                        .header("Authorization", "Bearer " + authorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "content", "非法三级评论",
                                "rootId", reply1Id,
                                "replyToUserId", commenter.getId()
                        ))))
                .andExpect(status().isBadRequest());

        assertThat(noteMapper.selectById(noteId).getCommentCount()).isEqualTo(3);

        // Verify comment tree
        MvcResult listRes = mockMvc.perform(get("/api/notes/" + noteId + "/comments"))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode listJson = objectMapper.readTree(listRes.getResponse().getContentAsString());
        assertThat(listJson.path("data").path("total").asLong()).isEqualTo(1);
        assertThat(listJson.path("data").path("items").get(0).path("replies").size()).isEqualTo(2);

        // 4. Delete root comment -> cascade soft delete all replies and recompute comment_count = 0
        mockMvc.perform(delete("/api/comments/" + rootId)
                        .header("Authorization", "Bearer " + commenterToken))
                .andExpect(status().isOk());

        assertThat(noteMapper.selectById(noteId).getCommentCount()).isEqualTo(0);

        mockMvc.perform(get("/api/notes/" + noteId + "/comments"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(0))
                .andExpect(jsonPath("$.data.items").isEmpty());
    }
}
