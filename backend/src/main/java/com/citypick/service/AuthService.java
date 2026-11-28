package com.citypick.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.citypick.common.BusinessException;
import com.citypick.common.TimeUtils;
import com.citypick.domain.dto.LoginRequest;
import com.citypick.domain.dto.RegisterRequest;
import com.citypick.domain.entity.User;
import com.citypick.domain.enums.UserRole;
import com.citypick.domain.enums.UserStatus;
import com.citypick.domain.vo.AuthResponseVO;
import com.citypick.domain.vo.UserSummaryVO;
import com.citypick.infra.RedisKeys;
import com.citypick.mapper.UserMapper;
import com.citypick.security.JwtService;
import com.citypick.security.LoginUser;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDateTime;

@Service
public class AuthService {

    private final UserMapper userMapper;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final StringRedisTemplate redisTemplate;

    public AuthService(UserMapper userMapper,
                       PasswordEncoder passwordEncoder,
                       JwtService jwtService,
                       StringRedisTemplate redisTemplate) {
        this.userMapper = userMapper;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.redisTemplate = redisTemplate;
    }

    public AuthResponseVO register(RegisterRequest req) {
        String username = req.getUsername().trim();
        User existing = userMapper.selectOne(
                new LambdaQueryWrapper<User>().eq(User::getUsername, username));
        if (existing != null) {
            throw BusinessException.conflict("用户名已存在");
        }

        LocalDateTime now = TimeUtils.now();
        User user = new User();
        user.setUsername(username);
        user.setPasswordHash(passwordEncoder.encode(req.getPassword()));
        String nickname = (req.getNickname() != null && !req.getNickname().isBlank())
                ? req.getNickname().trim()
                : username;
        user.setNickname(nickname);
        user.setBio("热爱城市漫步与探店记录的新成员");
        user.setRole(UserRole.MEMBER.name());
        user.setStatus(UserStatus.ACTIVE.name());
        user.setCreatedAt(now);
        user.setUpdatedAt(now);
        userMapper.insert(user);

        String token = jwtService.generateToken(user.getId(), user.getUsername(), user.getRole());
        return new AuthResponseVO(token, toSummary(user));
    }

    public AuthResponseVO login(LoginRequest req) {
        String username = req.getUsername().trim();
        User user = userMapper.selectOne(
                new LambdaQueryWrapper<User>().eq(User::getUsername, username));
        if (user == null || !passwordEncoder.matches(req.getPassword(), user.getPasswordHash())) {
            throw BusinessException.unauthorized("用户名或密码错误");
        }
        if (UserStatus.DISABLED.name().equals(user.getStatus())) {
            throw BusinessException.forbidden("账号已被禁用，请联系管理员");
        }
        String token = jwtService.generateToken(user.getId(), user.getUsername(), user.getRole());
        return new AuthResponseVO(token, toSummary(user));
    }

    public void logout(LoginUser loginUser) {
        if (loginUser == null || loginUser.getJti() == null) {
            return;
        }
        long remainingMs = loginUser.getExpiresAt().getTime() - System.currentTimeMillis();
        if (remainingMs > 0) {
            redisTemplate.opsForValue().set(
                    RedisKeys.authBlacklist(loginUser.getJti()),
                    "1",
                    Duration.ofMillis(remainingMs)
            );
        }
    }

    public UserSummaryVO getCurrentUserProfile(Long userId) {
        User user = userMapper.selectById(userId);
        if (user == null) {
            throw BusinessException.notFound("用户不存在");
        }
        return toSummary(user);
    }

    public static UserSummaryVO toSummary(User user) {
        if (user == null) {
            return null;
        }
        UserSummaryVO vo = new UserSummaryVO();
        vo.setId(user.getId());
        vo.setUsername(user.getUsername());
        vo.setNickname(user.getNickname());
        vo.setAvatarUrl(user.getAvatarUrl());
        vo.setBio(user.getBio());
        vo.setRole(user.getRole());
        vo.setStatus(user.getStatus());
        vo.setCreatedAt(user.getCreatedAt());
        return vo;
    }
}
