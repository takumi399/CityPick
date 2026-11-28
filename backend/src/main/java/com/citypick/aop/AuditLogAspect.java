package com.citypick.aop;

import com.citypick.common.TimeUtils;
import com.citypick.mapper.AuditLogMapper;
import com.citypick.security.SecurityUtils;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.aspectj.lang.JoinPoint;
import org.aspectj.lang.annotation.AfterReturning;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.stereotype.Component;

import java.lang.reflect.Method;

@Aspect
@Component
public class AuditLogAspect {

    private final AuditLogMapper auditLogMapper;
    private final ObjectMapper objectMapper;

    public AuditLogAspect(AuditLogMapper auditLogMapper, ObjectMapper objectMapper) {
        this.auditLogMapper = auditLogMapper;
        this.objectMapper = objectMapper;
    }

    @AfterReturning(pointcut = "@annotation(auditAnno)", returning = "result")
    public void afterReturning(JoinPoint joinPoint, AuditLog auditAnno, Object result) {
        Long operatorId = SecurityUtils.getCurrentUserId();
        if (operatorId == null) {
            return;
        }
        Long targetId = resolveTargetId(joinPoint, result);
        String detail = buildDetail(joinPoint.getArgs());

        com.citypick.domain.entity.AuditLog logEntity = new com.citypick.domain.entity.AuditLog();
        logEntity.setOperatorId(operatorId);
        logEntity.setAction(auditAnno.action());
        logEntity.setTargetType(auditAnno.targetType());
        logEntity.setTargetId(targetId);
        logEntity.setDetail(detail);
        logEntity.setCreatedAt(TimeUtils.now());
        auditLogMapper.insert(logEntity);
    }

    private Long resolveTargetId(JoinPoint joinPoint, Object result) {
        MethodSignature sig = (MethodSignature) joinPoint.getSignature();
        String[] paramNames = sig.getParameterNames();
        Object[] args = joinPoint.getArgs();
        if (paramNames != null) {
            for (int i = 0; i < paramNames.length; i++) {
                if ("id".equals(paramNames[i]) && args[i] instanceof Long l) {
                    return l;
                }
            }
        }
        for (Object arg : args) {
            if (arg instanceof Long l) {
                return l;
            }
        }
        if (result != null) {
            try {
                Method getId = result.getClass().getMethod("getId");
                Object val = getId.invoke(result);
                if (val instanceof Long l) {
                    return l;
                }
            } catch (Exception ignored) {
                // fallback to try getData() if ApiResponse
                try {
                    Method getData = result.getClass().getMethod("getData");
                    Object data = getData.invoke(result);
                    if (data != null) {
                        Method getId = data.getClass().getMethod("getId");
                        Object val = getId.invoke(data);
                        if (val instanceof Long l) {
                            return l;
                        }
                    }
                } catch (Exception ignored2) {
                    // no targetId available
                }
            }
        }
        return null;
    }

    private String buildDetail(Object[] args) {
        StringBuilder sb = new StringBuilder();
        for (Object arg : args) {
            if (arg == null || arg instanceof Long || arg instanceof Integer) {
                continue;
            }
            if (arg instanceof String s) {
                if (!s.isBlank()) {
                    if (!sb.isEmpty()) {
                        sb.append("; ");
                    }
                    sb.append(s.trim());
                }
                continue;
            }
            try {
                String json = objectMapper.writeValueAsString(arg);
                if (!sb.isEmpty()) {
                    sb.append("; ");
                }
                sb.append(json);
            } catch (Exception ignored) {
            }
        }
        String text = sb.toString();
        if (text.length() > 480) {
            return text.substring(0, 480);
        }
        return text.isEmpty() ? null : text;
    }
}
