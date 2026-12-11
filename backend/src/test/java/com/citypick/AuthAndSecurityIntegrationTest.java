package com.citypick;

import com.citypick.domain.entity.Channel;
import com.citypick.domain.entity.User;
import com.citypick.domain.enums.UserRole;
import com.citypick.domain.enums.UserStatus;
import com.citypick.infra.RedisKeys;
import com.citypick.security.LoginUser;
import com.citypick.support.BaseIntegrationTest;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AuthAndSecurityIntegrationTest extends BaseIntegrationTest {

    @Test
    void registerLoginLogoutBlacklistAndDuplicateUsername() throws Exception {
        Map<String, Object> regBody = Map.of(
                "username", "alice_01",
                "password", "pass1234",
                "nickname", "阿狸"
        );
        MvcResult regRes = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(regBody)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.token").isNotEmpty())
                .andExpect(jsonPath("$.data.user.username").value("alice_01"))
                .andExpect(jsonPath("$.data.user.role").value("MEMBER"))
                .andReturn();

        String regToken = objectMapper.readTree(regRes.getResponse().getContentAsString())
                .path("data").path("token").asText();

        // Duplicate username -> 409
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(regBody)))
                .andExpect(status().isConflict());

        // Wrong password -> 401
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "username", "alice_01",
                                "password", "wrongpass"
                        ))))
                .andExpect(status().isUnauthorized());

        // /me succeeds before logout
        mockMvc.perform(get("/api/auth/me")
                        .header("Authorization", "Bearer " + regToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.username").value("alice_01"));

        // Logout writes JWT jti to Redis blacklist
        LoginUser parsed = jwtService.parseToken(regToken);
        mockMvc.perform(post("/api/auth/logout")
                        .header("Authorization", "Bearer " + regToken))
                .andExpect(status().isOk());

        assertThat(redisTemplate.hasKey(RedisKeys.authBlacklist(parsed.getJti()))).isTrue();

        // Blacklisted token immediately rejected with 401
        mockMvc.perform(get("/api/auth/me")
                        .header("Authorization", "Bearer " + regToken))
                .andExpect(status().isUnauthorized());

        // Fresh login issues new valid token
        MvcResult loginRes = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "username", "alice_01",
                                "password", "pass1234"
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode loginJson = objectMapper.readTree(loginRes.getResponse().getContentAsString());
        String newToken = loginJson.path("data").path("token").asText();
        assertThat(newToken).isNotBlank().isNotEqualTo(regToken);
    }

    @Test
    void disabledUserTokenInvalidatedImmediatelyAndAdminAccessEnforced() throws Exception {
        User admin = createUser("admin", "admin123", UserRole.ADMIN);
        User member = createUser("bob_member", "city1234", UserRole.MEMBER);
        Channel cafe = createChannel("独立咖啡", "cafe", 1);

        String adminToken = tokenFor(admin);
        String memberToken = tokenFor(member);

        // Unauthenticated -> 401 on protected endpoint
        mockMvc.perform(get("/api/notes/following"))
                .andExpect(status().isUnauthorized());

        // Member cannot access admin API -> 403
        mockMvc.perform(get("/api/admin/overview")
                        .header("Authorization", "Bearer " + memberToken))
                .andExpect(status().isForbidden());

        // Member token works initially
        mockMvc.perform(get("/api/auth/me")
                        .header("Authorization", "Bearer " + memberToken))
                .andExpect(status().isOk());

        // Admin disables member
        mockMvc.perform(put("/api/admin/users/" + member.getId() + "/status")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("status", "DISABLED"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("DISABLED"));

        assertThat(redisTemplate.hasKey(RedisKeys.userDisabled(member.getId()))).isTrue();

        // Existing valid JWT immediately rejected with 401
        mockMvc.perform(get("/api/auth/me")
                        .header("Authorization", "Bearer " + memberToken))
                .andExpect(status().isUnauthorized());

        // Disabled user cannot login -> 403
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "username", "bob_member",
                                "password", "city1234"
                        ))))
                .andExpect(status().isForbidden());

        // Re-enable user restores login
        mockMvc.perform(put("/api/admin/users/" + member.getId() + "/status")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("status", "ACTIVE"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("ACTIVE"));

        assertThat(redisTemplate.hasKey(RedisKeys.userDisabled(member.getId()))).isFalse();
        assertThat(cafe.getId()).isNotNull();

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "username", "bob_member",
                                "password", "city1234"
                        ))))
                .andExpect(status().isOk());
    }

    @Test
    void adminCannotDisableSelfOrAnotherAdmin() throws Exception {
        User admin1 = createUser("admin_one", "admin123", UserRole.ADMIN);
        User admin2 = createUser("admin_two", "admin123", UserRole.ADMIN);
        String admin1Token = tokenFor(admin1);

        // Cannot disable self -> 400
        mockMvc.perform(put("/api/admin/users/" + admin1.getId() + "/status")
                        .header("Authorization", "Bearer " + admin1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("status", "DISABLED"))))
                .andExpect(status().isBadRequest());

        assertThat(redisTemplate.hasKey(RedisKeys.userDisabled(admin1.getId()))).isFalse();
        assertThat(userMapper.selectById(admin1.getId()).getStatus()).isEqualTo(UserStatus.ACTIVE.name());

        // Cannot disable another admin -> 400
        mockMvc.perform(put("/api/admin/users/" + admin2.getId() + "/status")
                        .header("Authorization", "Bearer " + admin1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("status", "DISABLED"))))
                .andExpect(status().isBadRequest());

        assertThat(redisTemplate.hasKey(RedisKeys.userDisabled(admin2.getId()))).isFalse();
        assertThat(userMapper.selectById(admin2.getId()).getStatus()).isEqualTo(UserStatus.ACTIVE.name());
    }
}
