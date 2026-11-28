package com.citypick.support;

import com.citypick.common.TimeUtils;
import com.citypick.domain.entity.Channel;
import com.citypick.domain.entity.User;
import com.citypick.domain.enums.UserRole;
import com.citypick.domain.enums.UserStatus;
import com.citypick.mapper.ChannelMapper;
import com.citypick.mapper.UserMapper;
import com.citypick.security.JwtService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@ActiveProfiles("test")
public abstract class BaseIntegrationTest {

    @Autowired
    protected MockMvc mockMvc;

    @Autowired
    protected ObjectMapper objectMapper;

    @Autowired
    protected JdbcTemplate jdbcTemplate;

    @Autowired
    protected StringRedisTemplate redisTemplate;

    @Autowired
    protected UserMapper userMapper;

    @Autowired
    protected ChannelMapper channelMapper;

    @Autowired
    protected PasswordEncoder passwordEncoder;

    @Autowired
    protected JwtService jwtService;

    @BeforeEach
    void resetDatabaseAndRedis() {
        jdbcTemplate.execute("SET FOREIGN_KEY_CHECKS = 0");
        for (String table : List.of(
                "audit_logs", "user_follows", "comments",
                "note_bookmarks", "note_likes", "note_tags",
                "tags", "note_images", "notes", "channels", "users"
        )) {
            jdbcTemplate.execute("TRUNCATE TABLE " + table);
        }
        jdbcTemplate.execute("SET FOREIGN_KEY_CHECKS = 1");

        redisTemplate.execute((RedisCallback<Object>) connection -> {
            connection.serverCommands().flushDb();
            return null;
        });
    }

    protected User createUser(String username, String password, UserRole role) {
        LocalDateTime now = TimeUtils.now();
        User u = new User();
        u.setUsername(username);
        u.setPasswordHash(passwordEncoder.encode(password));
        u.setNickname(username + "_nick");
        u.setBio("测试成员简介");
        u.setRole(role.name());
        u.setStatus(UserStatus.ACTIVE.name());
        u.setCreatedAt(now);
        u.setUpdatedAt(now);
        userMapper.insert(u);
        return u;
    }

    protected String tokenFor(User user) {
        return jwtService.generateToken(user.getId(), user.getUsername(), user.getRole());
    }

    protected Channel createChannel(String name, String code, int sortOrder) {
        LocalDateTime now = TimeUtils.now();
        Channel c = new Channel();
        c.setName(name);
        c.setCode(code);
        c.setDescription(name + "频道描述");
        c.setSortOrder(sortOrder);
        c.setEnabled(true);
        c.setCreatedAt(now);
        c.setUpdatedAt(now);
        channelMapper.insert(c);
        return c;
    }

    protected Long createPublishedNoteViaApi(String token,
                                            Long channelId,
                                            String title,
                                            String content,
                                            String spot,
                                            List<String> tags) throws Exception {
        Map<String, Object> body = Map.of(
                "title", title,
                "content", content,
                "channelId", channelId,
                "spot", spot,
                "tags", tags,
                "imageUrls", List.of("/uploads/seed/note-01.jpg"),
                "publish", true
        );
        MvcResult res = mockMvc.perform(post("/api/notes")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode json = objectMapper.readTree(res.getResponse().getContentAsString());
        return json.path("data").path("id").asLong();
    }
}
