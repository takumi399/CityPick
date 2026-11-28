package com.citypick.aop;

import com.citypick.common.BusinessException;
import com.citypick.common.ClientIpUtils;
import com.citypick.infra.RedisKeys;
import com.citypick.security.SecurityUtils;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.core.annotation.Order;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.HexFormat;

@Aspect
@Component
@Order(2)
public class PreventResubmitAspect {

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;

    public PreventResubmitAspect(StringRedisTemplate redisTemplate, ObjectMapper objectMapper) {
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
    }

    @Around("@annotation(preventResubmit)")
    public Object around(ProceedingJoinPoint joinPoint, PreventResubmit preventResubmit) throws Throwable {
        ServletRequestAttributes attrs = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        HttpServletRequest request = attrs != null ? attrs.getRequest() : null;

        Long userId = SecurityUtils.getCurrentUserId();
        String identity = userId != null ? "u:" + userId : "ip:" + ClientIpUtils.resolveClientIp(request);

        String method = request != null ? request.getMethod() : "CALL";
        String uri = request != null ? request.getRequestURI() : joinPoint.getSignature().toShortString();
        String signature = sha256(method + ":" + uri + ":" + serializeArgs(joinPoint.getArgs()));
        String redisKey = RedisKeys.resubmit(identity, signature);

        Boolean locked = redisTemplate.opsForValue()
                .setIfAbsent(redisKey, "1", Duration.ofSeconds(preventResubmit.ttlSeconds()));
        if (!Boolean.TRUE.equals(locked)) {
            throw BusinessException.conflict("请勿重复提交");
        }
        try {
            return joinPoint.proceed();
        } catch (Throwable ex) {
            redisTemplate.delete(redisKey);
            throw ex;
        }
    }

    private String serializeArgs(Object[] args) {
        try {
            return objectMapper.writeValueAsString(args);
        } catch (Exception ex) {
            return String.valueOf(args != null ? args.length : 0);
        }
    }

    private String sha256(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(input.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest).substring(0, 24);
        } catch (Exception ex) {
            return String.valueOf(input.hashCode());
        }
    }
}
