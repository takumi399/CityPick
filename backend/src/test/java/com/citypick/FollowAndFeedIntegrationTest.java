package com.citypick;

import com.citypick.domain.entity.Channel;
import com.citypick.domain.entity.User;
import com.citypick.domain.enums.UserRole;
import com.citypick.infra.RedisKeys;
import com.citypick.support.BaseIntegrationTest;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MvcResult;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class FollowAndFeedIntegrationTest extends BaseIntegrationTest {

    @Test
    void followingFeedFanOutRebuildAndUnfollowIsolation() throws Exception {
        User follower = createUser("fan_user", "city1234", UserRole.MEMBER);
        User creator = createUser("creator_b", "city1234", UserRole.MEMBER);
        Channel cafe = createChannel("独立咖啡", "cafe", 1);

        String followerToken = tokenFor(follower);
        String creatorToken = tokenFor(creator);

        // Self-follow rejected with 400
        mockMvc.perform(post("/api/users/" + follower.getId() + "/follow")
                        .header("Authorization", "Bearer " + followerToken))
                .andExpect(status().isBadRequest());

        // Follow creator
        mockMvc.perform(post("/api/users/" + creator.getId() + "/follow")
                        .header("Authorization", "Bearer " + followerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.followed").value(true))
                .andExpect(jsonPath("$.data.followerCount").value(1));

        // Creator publishes a note -> fans out to follower's inbox
        Long noteId = createPublishedNoteViaApi(
                creatorToken, cafe.getId(),
                "关注流写扩散笔记", "新鲜出炉的咖啡馆记录", "武康路", List.of("手冲")
        );

        assertThat(redisTemplate.opsForZSet().score(
                RedisKeys.feedInbox(follower.getId()), String.valueOf(noteId))).isNotNull();

        mockMvc.perform(get("/api/notes/following")
                        .header("Authorization", "Bearer " + followerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items.length()").value(1))
                .andExpect(jsonPath("$.data.items[0].id").value(noteId));

        // Delete Redis inbox cache -> falls back to MySQL and rebuilds inbox
        redisTemplate.delete(RedisKeys.feedInbox(follower.getId()));
        assertThat(redisTemplate.hasKey(RedisKeys.feedInbox(follower.getId()))).isFalse();

        mockMvc.perform(get("/api/notes/following")
                        .header("Authorization", "Bearer " + followerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items.length()").value(1))
                .andExpect(jsonPath("$.data.items[0].id").value(noteId));
        assertThat(redisTemplate.hasKey(RedisKeys.feedInbox(follower.getId()))).isTrue();

        // Unfollow isolates creator's notes from follower's feed
        mockMvc.perform(delete("/api/users/" + creator.getId() + "/follow")
                        .header("Authorization", "Bearer " + followerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.followed").value(false))
                .andExpect(jsonPath("$.data.followerCount").value(0));

        mockMvc.perform(get("/api/notes/following")
                        .header("Authorization", "Bearer " + followerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items").isEmpty());
    }

    @Test
    void mutualFollowingUsesRedisSetIntersectionWithMysqlFallback() throws Exception {
        User uA = createUser("user_a", "city1234", UserRole.MEMBER);
        User uB = createUser("user_b", "city1234", UserRole.MEMBER);
        User uC = createUser("user_c", "city1234", UserRole.MEMBER);
        User uD = createUser("user_d", "city1234", UserRole.MEMBER);
        User uE = createUser("user_e", "city1234", UserRole.MEMBER);

        String tokenA = tokenFor(uA);
        String tokenB = tokenFor(uB);

        // A follows C and D
        mockMvc.perform(post("/api/users/" + uC.getId() + "/follow").header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/users/" + uD.getId() + "/follow").header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk());

        // B follows D and E
        mockMvc.perform(post("/api/users/" + uD.getId() + "/follow").header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/users/" + uE.getId() + "/follow").header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isOk());

        // Unauthenticated mutual-following -> 401
        mockMvc.perform(get("/api/users/" + uB.getId() + "/mutual-following"))
                .andExpect(status().isUnauthorized());

        // Flush Redis following sets to verify MySQL rebuild + SINTER
        redisTemplate.delete(List.of(
                RedisKeys.userFollowing(uA.getId()),
                RedisKeys.userFollowingReady(uA.getId()),
                RedisKeys.userFollowing(uB.getId()),
                RedisKeys.userFollowingReady(uB.getId())
        ));

        mockMvc.perform(get("/api/users/" + uB.getId())
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.mutualFollowingCount").value(1))
                .andExpect(jsonPath("$.data.mutualFollowingPreview[0].id").value(uD.getId()));

        MvcResult mutualRes = mockMvc.perform(get("/api/users/" + uB.getId() + "/mutual-following")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode items = objectMapper.readTree(mutualRes.getResponse().getContentAsString())
                .path("data").path("items");
        List<Long> ids = new ArrayList<>();
        items.forEach(n -> ids.add(n.path("id").asLong()));
        assertThat(ids).containsExactly(uD.getId());
    }
}
