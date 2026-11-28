package com.citypick.aop;

import com.citypick.common.BusinessException;
import com.citypick.common.ClientIpUtils;
import com.citypick.infra.RedisKeys;
import com.citypick.security.SecurityUtils;
import jakarta.servlet.http.HttpServletRequest;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.core.annotation.Order;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.List;
import java.util.UUID;

@Aspect
@Component
@Order(1)
public class RateLimitAspect {

    private static final DefaultRedisScript<Long> SLIDING_WINDOW_SCRIPT = new DefaultRedisScript<>(
            """
            local key = KEYS[1]
            local now = tonumber(ARGV[1])
            local windowStart = tonumber(ARGV[2])
            local maxReq = tonumber(ARGV[3])
            local windowMs = tonumber(ARGV[4])
            local member = ARGV[5]
            redis.call('ZREMRANGEBYSCORE', key, 0, windowStart)
            local count = redis.call('ZCARD', key)
            if count >= maxReq then
                return 0
            end
            redis.call('ZADD', key, now, member)
            redis.call('PEXPIRE', key, windowMs)
            return 1
            """,
            Long.class
    );

    private final StringRedisTemplate redisTemplate;

    public RateLimitAspect(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    @Around("@annotation(rateLimit)")
    public Object around(ProceedingJoinPoint joinPoint, RateLimit rateLimit) throws Throwable {
        String identity = resolveIdentity();
        String redisKey = RedisKeys.rateLimit(rateLimit.key(), identity);
        long now = System.currentTimeMillis();
        long windowMs = rateLimit.windowSeconds() * 1000L;
        long windowStart = now - windowMs;
        String member = now + ":" + UUID.randomUUID();

        Long allowed = redisTemplate.execute(
                SLIDING_WINDOW_SCRIPT,
                List.of(redisKey),
                String.valueOf(now),
                String.valueOf(windowStart),
                String.valueOf(rateLimit.maxRequests()),
                String.valueOf(windowMs),
                member
        );

        if (allowed == null || allowed == 0L) {
            throw BusinessException.tooManyRequests("操作过于频繁，请稍后再试");
        }
        return joinPoint.proceed();
    }

    private String resolveIdentity() {
        Long userId = SecurityUtils.getCurrentUserId();
        if (userId != null) {
            return "u:" + userId;
        }
        ServletRequestAttributes attrs = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        HttpServletRequest req = attrs != null ? attrs.getRequest() : null;
        return "ip:" + ClientIpUtils.resolveClientIp(req);
    }
}
