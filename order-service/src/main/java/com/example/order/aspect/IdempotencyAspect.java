package com.example.order.aspect;

import com.example.common.dto.DeliveryOrderDto;
import com.example.order.entity.IdempotencyRecord;
import com.example.order.repository.IdempotencyRecordRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import tools.jackson.databind.ObjectMapper;

import java.util.Optional;

@Slf4j
@Aspect
@Component
@RequiredArgsConstructor
public class IdempotencyAspect {

    private final IdempotencyRecordRepository idempotencyRecordRepository;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Around("@annotation(com.example.order.annotation.IdempotentRequest)")
    public Object enforceIdempotency(ProceedingJoinPoint joinPoint) throws Throwable {
        String key = extractIdempotencyKey(joinPoint.getArgs());

        if (key == null || key.isBlank()) {
            return joinPoint.proceed();
        }

        String userId = resolveCurrentUserId();

        Optional<IdempotencyRecord> existing =
                idempotencyRecordRepository.findByUserIdAndIdempotencyKey(userId, key);
        if (existing.isPresent()) {
            log.info("[Idempotency] Повторний запит від user='{}' з ключем '{}'. Повернення збереженої відповіді.",
                    userId, key);
            return objectMapper.readValue(existing.get().getResponseBody(), DeliveryOrderDto.class);
        }

        Object result = joinPoint.proceed();

        if (result != null) {
            try {
                String jsonBody = objectMapper.writeValueAsString(result);
                idempotencyRecordRepository.save(new IdempotencyRecord(userId, key, jsonBody));
                log.info("[Idempotency] Збережено результат для user='{}', key='{}'", userId, key);
            } catch (DataIntegrityViolationException ex) {
                log.warn("[Idempotency] Паралельний дублікат для user='{}', key='{}'. Читання збереженого запису.",
                        userId, key);
                return idempotencyRecordRepository.findByUserIdAndIdempotencyKey(userId, key)
                        .map(rec -> objectMapper.readValue(rec.getResponseBody(), DeliveryOrderDto.class))
                        .orElse((DeliveryOrderDto) result);
            }
        }

        return result;
    }

    private String resolveCurrentUserId() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.isAuthenticated() && auth.getName() != null) {
            return auth.getName();
        }
        return "anonymous";
    }

    private String extractIdempotencyKey(Object[] args) {
        ServletRequestAttributes attributes =
                (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        if (attributes != null) {
            String headerKey = attributes.getRequest().getHeader("Idempotency-Key");
            if (headerKey != null && !headerKey.isBlank()) {
                return headerKey.trim();
            }
        }
        for (Object arg : args) {
            if (arg instanceof String strArg && !strArg.isBlank()) {
                return strArg.trim();
            }
        }
        return null;
    }
}