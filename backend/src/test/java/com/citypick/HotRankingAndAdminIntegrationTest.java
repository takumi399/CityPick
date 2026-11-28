package com.citypick;

import com.citypick.domain.entity.Channel;
import com.citypick.domain.entity.User;
import com.citypick.domain.enums.UserRole;
import com.citypick.service.HotRankingService;
import com.citypick.support.BaseIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class HotRankingAndAdminIntegrationTest extends BaseIntegrationTest {

    @Autowired
    private HotRankingService hotRankingService;

    @Test
    void hotRankingWindowAndAdminTakedownRestoreWorkflow() throws Exception {
        User admin = createUser("admin", "admin123", UserRole.ADMIN);
        User author = createUser("hot_author", "city1234", UserRole.MEMBER);
        User fan = createUser("hot_fan", "city1234", UserRole.MEMBER);
        Channel cafe = createChannel("独立咖啡", "cafe", 1);

        String adminToken = tokenFor(admin);
        String authorToken = tokenFor(author);
        String fanToken = tokenFor(fan);

        // Fan follows author
        mockMvc.perform(post("/api/users/" + author.getId() + "/follow")
                        .header("Authorization", "Bearer " + fanToken))
                .andExpect(status().isOk());

        Long topNoteId = createPublishedNoteViaApi(
                authorToken, cafe.getId(),
                "高热度精品咖啡店", "拿铁拉花超稳", "安福路", List.of("咖啡")
        );
        Long secondNoteId = createPublishedNoteViaApi(
                authorToken, cafe.getId(),
                "普通热度街角咖啡", "路过顺手买了一杯", "长乐路", List.of("咖啡")
        );
        Long oldNoteId = createPublishedNoteViaApi(
                authorToken, cafe.getId(),
                "八天前发布的旧笔记", "不该出现在7天热榜里", "巨鹿路", List.of("咖啡")
        );

        // Boost topNote with like & bookmark & comment
        mockMvc.perform(post("/api/notes/" + topNoteId + "/like").header("Authorization", "Bearer " + fanToken))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/notes/" + topNoteId + "/bookmark").header("Authorization", "Bearer " + fanToken))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/notes/" + topNoteId + "/comments")
                        .header("Authorization", "Bearer " + fanToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("content", "非常推荐"))))
                .andExpect(status().isOk());

        // Backdate oldNote to 8 days ago and recompute hot ranking
        jdbcTemplate.update(
                "UPDATE notes SET published_at = ? WHERE id = ?",
                Timestamp.valueOf(LocalDateTime.now().minusDays(8)),
                oldNoteId
        );
        hotRankingService.recomputeHotRanking();

        mockMvc.perform(get("/api/notes/hot"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items.length()").value(2))
                .andExpect(jsonPath("$.data.items[0].id").value(topNoteId))
                .andExpect(jsonPath("$.data.items[0].rank").value(1))
                .andExpect(jsonPath("$.data.items[1].id").value(secondNoteId));

        // Admin takedowns topNote
        String reason = "存在未核实广告推广内容";
        mockMvc.perform(post("/api/admin/notes/" + topNoteId + "/takedown")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("reason", reason))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("HIDDEN"))
                .andExpect(jsonPath("$.data.takedownReason").value(reason));

        // Immediately removed from hot ranking, discover, and follower's following feed
        mockMvc.perform(get("/api/notes/hot"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items.length()").value(1))
                .andExpect(jsonPath("$.data.items[0].id").value(secondNoteId));

        mockMvc.perform(get("/api/notes/discover"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items.length()").value(2));

        mockMvc.perform(get("/api/notes/following")
                        .header("Authorization", "Bearer " + fanToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items.length()").value(2));

        // Other member / public gets 404 on hidden note detail
        mockMvc.perform(get("/api/notes/" + topNoteId)
                        .header("Authorization", "Bearer " + fanToken))
                .andExpect(status().isNotFound());

        // Author still sees hidden note & takedownReason
        mockMvc.perform(get("/api/notes/" + topNoteId)
                        .header("Authorization", "Bearer " + authorToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("HIDDEN"))
                .andExpect(jsonPath("$.data.takedownReason").value(reason));

        // Author CANNOT self-republish hidden note -> 403
        mockMvc.perform(put("/api/notes/" + topNoteId)
                        .header("Authorization", "Bearer " + authorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "title", "试图自己重新发布",
                                "content", "测试内容",
                                "channelId", cafe.getId(),
                                "spot", "安福路",
                                "tags", List.of("咖啡"),
                                "imageUrls", List.of("/uploads/seed/note-01.jpg"),
                                "publish", true
                        ))))
                .andExpect(status().isForbidden());

        // Admin restores note -> returns to hot ranking and public detail
        mockMvc.perform(post("/api/admin/notes/" + topNoteId + "/restore")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PUBLISHED"));

        mockMvc.perform(get("/api/notes/hot"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items.length()").value(2))
                .andExpect(jsonPath("$.data.items[0].id").value(topNoteId));

        mockMvc.perform(get("/api/notes/" + topNoteId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PUBLISHED"));
    }
}
