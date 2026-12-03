package com.example.order.aspect;

import com.example.common.dto.DeliveryOrderDto;
import com.example.order.entity.IdempotencyRecord;
import com.example.order.repository.IdempotencyRecordRepository;
import org.aspectj.lang.ProceedingJoinPoint;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class IdempotencyUserBoundTest {

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("1. Однаковий Idempotency-Key від різних користувачів створює два окремі замовлення")
    void sameKeyFromDifferentUsers_treatedAsDistinctRequests() throws Throwable {
        IdempotencyRecordRepository repo = mock(IdempotencyRecordRepository.class);
        IdempotencyAspect aspect = new IdempotencyAspect(repo);
        ProceedingJoinPoint pjp = mock(ProceedingJoinPoint.class);

        DeliveryOrderDto dto = new DeliveryOrderDto();
        dto.setCustomerTag("Buyer");
        when(pjp.getArgs()).thenReturn(new Object[]{dto, "shared-key-1"});

        DeliveryOrderDto orderUser1 = new DeliveryOrderDto();
        orderUser1.setId(10L);
        DeliveryOrderDto orderUser2 = new DeliveryOrderDto();
        orderUser2.setId(20L);

        when(repo.findByUserIdAndIdempotencyKey("user_alpha", "shared-key-1")).thenReturn(Optional.empty());
        when(repo.findByUserIdAndIdempotencyKey("user_beta", "shared-key-1")).thenReturn(Optional.empty());
        when(pjp.proceed()).thenReturn(orderUser1).thenReturn(orderUser2);

        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("user_alpha", null, List.of())
        );
        DeliveryOrderDto res1 = (DeliveryOrderDto) aspect.enforceIdempotency(pjp);

        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("user_beta", null, List.of())
        );
        DeliveryOrderDto res2 = (DeliveryOrderDto) aspect.enforceIdempotency(pjp);

        assertEquals(10L, res1.getId());
        assertEquals(20L, res2.getId());
        verify(pjp, times(2)).proceed();
        verify(repo, times(2)).save(any(IdempotencyRecord.class));
    }

    @Test
    @DisplayName("2. При помилці виконання (5xx/RuntimeException) запис не зберігається і клієнт може повторити запит")
    void failedRequest_doesNotSaveRecord_allowsRetry() throws Throwable {
        IdempotencyRecordRepository repo = mock(IdempotencyRecordRepository.class);
        IdempotencyAspect aspect = new IdempotencyAspect(repo);
        ProceedingJoinPoint pjp = mock(ProceedingJoinPoint.class);

        DeliveryOrderDto dto = new DeliveryOrderDto();
        when(pjp.getArgs()).thenReturn(new Object[]{dto, "retryable-key"});
        when(repo.findByUserIdAndIdempotencyKey("anonymous", "retryable-key")).thenReturn(Optional.empty());

        DeliveryOrderDto successOrder = new DeliveryOrderDto();
        successOrder.setId(33L);

        when(pjp.proceed())
                .thenThrow(new RuntimeException("Simulated 500 Internal Server Error"))
                .thenReturn(successOrder);

        assertThrows(RuntimeException.class, () -> aspect.enforceIdempotency(pjp));
        verify(repo, never()).save(any());

        DeliveryOrderDto retryResult = (DeliveryOrderDto) aspect.enforceIdempotency(pjp);
        assertEquals(33L, retryResult.getId());
        verify(repo, times(1)).save(any(IdempotencyRecord.class));
    }

    @Test
    @DisplayName("3. Запити без Idempotency-Key виконуються у звичайному режимі без звернення до БД")
    void missingHeader_proceedsNormallyWithoutPersistence() throws Throwable {
        IdempotencyRecordRepository repo = mock(IdempotencyRecordRepository.class);
        IdempotencyAspect aspect = new IdempotencyAspect(repo);
        ProceedingJoinPoint pjp = mock(ProceedingJoinPoint.class);

        DeliveryOrderDto dto = new DeliveryOrderDto();
        when(pjp.getArgs()).thenReturn(new Object[]{dto, null});
        when(pjp.proceed()).thenReturn(dto);

        aspect.enforceIdempotency(pjp);
        aspect.enforceIdempotency(pjp);

        verify(pjp, times(2)).proceed();
        verifyNoInteractions(repo);
    }
}