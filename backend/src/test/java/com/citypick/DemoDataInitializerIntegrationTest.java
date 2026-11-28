package com.citypick;

import com.citypick.config.DemoDataInitializer;
import com.citypick.domain.enums.NoteStatus;
import com.citypick.infra.RedisKeys;
import com.citypick.mapper.NoteMapper;
import com.citypick.support.BaseIntegrationTest;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.citypick.domain.entity.Note;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@TestPropertySource(properties = "citypick.seed.enabled=true")
class DemoDataInitializerIntegrationTest extends BaseIntegrationTest {

    @Autowired
    private DemoDataInitializer demoDataInitializer;

    @Autowired
    private NoteMapper noteMapper;

    @Value("${citypick.upload.dir}")
    private String uploadDir;

    @Test
    void seedsDemoDataIdempotentlyWithImagesAndCaches() throws Exception {
        // BaseIntegrationTest.resetDatabaseAndRedis() cleared tables before test -> run initializer explicitly
        demoDataInitializer.run(null);

        assertThat(userMapper.selectCount(null)).isEqualTo(6L);
        assertThat(channelMapper.selectCount(null)).isEqualTo(6L);
        assertThat(noteMapper.selectCount(new LambdaQueryWrapper<Note>().eq(Note::getStatus, NoteStatus.PUBLISHED.name())))
                .isEqualTo(16L);
        assertThat(noteMapper.selectCount(new LambdaQueryWrapper<Note>().eq(Note::getStatus, NoteStatus.DRAFT.name())))
                .isEqualTo(2L);
        assertThat(noteMapper.selectCount(new LambdaQueryWrapper<Note>().eq(Note::getStatus, NoteStatus.HIDDEN.name())))
                .isEqualTo(1L);

        // Verify all 16 seed images copied to uploadDir/seed
        Path seedDir = Paths.get(uploadDir).toAbsolutePath().normalize().resolve("seed");
        for (int i = 1; i <= 16; i++) {
            Path img = seedDir.resolve(String.format("note-%02d.jpg", i));
            assertThat(Files.exists(img)).isTrue();
            assertThat(Files.size(img)).isGreaterThan(0L);
        }

        // Verify hot ranking ZSet populated with 16 notes
        assertThat(redisTemplate.opsForZSet().zCard(RedisKeys.HOT_NOTES_7D)).isEqualTo(16L);

        // Idempotent second run does not duplicate data
        demoDataInitializer.run(null);
        assertThat(userMapper.selectCount(null)).isEqualTo(6L);
        assertThat(noteMapper.selectCount(null)).isEqualTo(19L);

        // Verify seeded accounts can login and access discover/hot
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "username", "admin",
                                "password", "admin123"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.user.role").value("ADMIN"));

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "username", "linxi",
                                "password", "city1234"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.user.role").value("MEMBER"));

        mockMvc.perform(get("/api/notes/hot").param("limit", "20"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items.length()").value(16));
    }
}
