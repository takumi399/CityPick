package com.citypick;

import com.citypick.domain.entity.Channel;
import com.citypick.domain.entity.User;
import com.citypick.domain.enums.UserRole;
import com.citypick.support.BaseIntegrationTest;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MvcResult;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class RateLimitAuditUploadIntegrationTest extends BaseIntegrationTest {

    @Test
    void rateLimitTriggers429OnExcessiveComments() throws Exception {
        User author = createUser("rl_author", "city1234", UserRole.MEMBER);
        Channel cafe = createChannel("独立咖啡", "cafe", 1);
        String token = tokenFor(author);

        Long noteId = createPublishedNoteViaApi(
                token, cafe.getId(),
                "限流测试笔记", "正文内容", "永康路", List.of("咖啡")
        );

        // Comment rate limit is 15 requests / 60s
        for (int i = 1; i <= 15; i++) {
            mockMvc.perform(post("/api/notes/" + noteId + "/comments")
                            .header("Authorization", "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of("content", "第" + i + "条评论"))))
                    .andExpect(status().isOk());
        }

        // 16th request within window must trigger 429 Too Many Requests
        mockMvc.perform(post("/api/notes/" + noteId + "/comments")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("content", "第16条触发限流"))))
                .andExpect(status().isTooManyRequests());
    }

    @Test
    void auditLogPersistsAdminOperationsAndOverviewAggregates() throws Exception {
        User admin = createUser("admin", "admin123", UserRole.ADMIN);
        User author = createUser("audit_author", "city1234", UserRole.MEMBER);
        String adminToken = tokenFor(admin);
        String authorToken = tokenFor(author);

        // Admin creates a channel -> @AuditLog CHANNEL_CREATE
        MvcResult chRes = mockMvc.perform(post("/api/admin/channels")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "城市书房",
                                "code", "study",
                                "description", "24小时自习室与公共书房",
                                "sortOrder", 7,
                                "enabled", true
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        Long channelId = objectMapper.readTree(chRes.getResponse().getContentAsString())
                .path("data").path("id").asLong();

        Long noteId = createPublishedNoteViaApi(
                authorToken, channelId,
                "书房体验", "灯光护眼很安静", "淮海路", List.of("书房")
        );

        // Admin takedown -> @AuditLog NOTE_TAKEDOWN
        mockMvc.perform(post("/api/admin/notes/" + noteId + "/takedown")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("reason", "测试下架审计"))))
                .andExpect(status().isOk());

        // Query audit logs
        MvcResult logRes = mockMvc.perform(get("/api/admin/audit-logs")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode logData = objectMapper.readTree(logRes.getResponse().getContentAsString()).path("data");
        assertThat(logData.path("total").asLong()).isEqualTo(2);
        assertThat(logData.path("items").get(0).path("action").asText()).isEqualTo("NOTE_TAKEDOWN");
        assertThat(logData.path("items").get(0).path("detail").asText()).contains("测试下架审计");
        assertThat(logData.path("items").get(0).path("operator").path("username").asText()).isEqualTo("admin");
        assertThat(logData.path("items").get(1).path("action").asText()).isEqualTo("CHANNEL_CREATE");

        // Overview endpoint works cleanly
        mockMvc.perform(get("/api/admin/overview")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.kpis.totalUsers").value(2))
                .andExpect(jsonPath("$.data.kpis.hiddenNotes").value(1));
    }

    @Test
    void uploadValidatesMagicBytesAndReturnsUrl() throws Exception {
        User user = createUser("uploader", "city1234", UserRole.MEMBER);
        String token = tokenFor(user);

        // Valid minimal JPEG header + bytes
        byte[] jpegBytes = new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 16, 'J', 'F', 'I', 'F', 0, 1};
        MockMultipartFile validFile = new MockMultipartFile(
                "file", "photo.jpg", "image/jpeg", jpegBytes
        );

        MvcResult okRes = mockMvc.perform(multipart("/api/uploads/images")
                        .file(validFile)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        String url = objectMapper.readTree(okRes.getResponse().getContentAsString())
                .path("data").path("url").asText();
        assertThat(url).startsWith("/uploads/").endsWith(".jpg");

        // Fake .jpg file with plain text content -> 400
        MockMultipartFile fakeFile = new MockMultipartFile(
                "file", "evil.jpg", "image/jpeg", "not-an-image-payload".getBytes()
        );
        mockMvc.perform(multipart("/api/uploads/images")
                        .file(fakeFile)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest());
    }
}
