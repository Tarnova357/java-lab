package com.example.order.aspect;

import com.example.common.dto.DeliveryOrderDto;
import com.example.common.enums.AccountStatus;
import com.example.order.annotation.MaskCustomerTag;
import com.example.order.entity.IdempotencyRecord;
import com.example.order.port.AssetPricingPort;
import com.example.order.port.StorageAccountStatusPort;
import com.example.order.repository.IdempotencyRecordRepository;
import org.aspectj.lang.ProceedingJoinPoint;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AspectsUnitTest {

    @Mock
    private AssetPricingPort assetPricingPort;

    @Mock
    private StorageAccountStatusPort storageAccountStatusPort;

    @Mock
    private ProceedingJoinPoint proceedingJoinPoint;

    @InjectMocks
    private ActiveStorageValidationAspect activeStorageValidationAspect;

    @Test
    @DisplayName("ActiveStorageValidationAspect: дозволяє замовлення, якщо сховище ACTIVE")
    void activeStorageAspect_whenAccountActive_callsProceed() throws Throwable {
        DeliveryOrderDto orderDto = new DeliveryOrderDto();
        orderDto.setVirtualAssetId(10L);

        when(proceedingJoinPoint.getArgs()).thenReturn(new Object[]{orderDto});
        when(assetPricingPort.getAssetPricing(10L))
                .thenReturn(new AssetPricingPort.AssetPricingInfo(10L, "ROBLOX", 15.0, 1L));
        when(storageAccountStatusPort.getStorageAccountStatus(1L))
                .thenReturn(new StorageAccountStatusPort.StorageAccountStatusInfo(1L, "bot_active", AccountStatus.ACTIVE));
        when(proceedingJoinPoint.proceed()).thenReturn(orderDto);

        Object result = activeStorageValidationAspect.validateOrderStorageAccount(proceedingJoinPoint);

        assertEquals(orderDto, result);
        verify(proceedingJoinPoint, times(1)).proceed();
    }

    @Test
    @DisplayName("ActiveStorageValidationAspect: блокує замовлення, якщо сховище FROZEN")
    void activeStorageAspect_whenAccountFrozen_throwsExceptionAndSkipsProceed() throws Throwable {
        DeliveryOrderDto orderDto = new DeliveryOrderDto();
        orderDto.setVirtualAssetId(10L);

        when(proceedingJoinPoint.getArgs()).thenReturn(new Object[]{orderDto});
        when(assetPricingPort.getAssetPricing(10L))
                .thenReturn(new AssetPricingPort.AssetPricingInfo(10L, "ROBLOX", 15.0, 1L));
        when(storageAccountStatusPort.getStorageAccountStatus(1L))
                .thenReturn(new StorageAccountStatusPort.StorageAccountStatusInfo(1L, "bot_frozen", AccountStatus.FROZEN));

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> activeStorageValidationAspect.validateOrderStorageAccount(proceedingJoinPoint));

        assertTrue(ex.getMessage().contains("FROZEN"));
        verify(proceedingJoinPoint, never()).proceed();
    }

    @Test
    @DisplayName("IdempotencyAspect: при дублікаті ключа повертає збережену відповідь з БД")
    void idempotencyAspect_whenDuplicateKey_returnsCachedAndSkipsSecondProceed() throws Throwable {
        IdempotencyRecordRepository recordRepository = mock(IdempotencyRecordRepository.class);
        IdempotencyAspect idempotencyAspect = new IdempotencyAspect(recordRepository);

        DeliveryOrderDto inputDto = new DeliveryOrderDto();
        inputDto.setCustomerTag("Player_One");

        DeliveryOrderDto expectedResponse = new DeliveryOrderDto();
        expectedResponse.setId(100L);
        expectedResponse.setCustomerTag("Player_One");

        IdempotencyRecord savedRecord = new IdempotencyRecord(
                "anonymous",
                "idem-key-777",
                "{\"id\":100,\"customerTag\":\"Player_One\"}"
        );

        when(proceedingJoinPoint.getArgs()).thenReturn(new Object[]{inputDto, "idem-key-777"});
        when(proceedingJoinPoint.proceed()).thenReturn(expectedResponse);
        when(recordRepository.findByUserIdAndIdempotencyKey("anonymous", "idem-key-777"))
                .thenReturn(Optional.empty())
                .thenReturn(Optional.of(savedRecord));

        DeliveryOrderDto firstResult = (DeliveryOrderDto) idempotencyAspect.enforceIdempotency(proceedingJoinPoint);
        DeliveryOrderDto secondResult = (DeliveryOrderDto) idempotencyAspect.enforceIdempotency(proceedingJoinPoint);

        assertEquals(100L, firstResult.getId());
        assertEquals(100L, secondResult.getId());
        assertEquals("Player_One", secondResult.getCustomerTag());
        verify(proceedingJoinPoint, times(1)).proceed();
        verify(recordRepository, times(1)).save(any(IdempotencyRecord.class));
    }

    @Test
    @DisplayName("CustomerTagMaskingAspect: маскує довгий customerTag")
    void customerTagMaskingAspect_whenStandardTag_masksMiddleCharacters() throws Throwable {
        CustomerTagMaskingAspect maskingAspect = new CustomerTagMaskingAspect();

        MaskCustomerTag annotation = mock(MaskCustomerTag.class);
        when(annotation.visiblePrefix()).thenReturn(2);
        when(annotation.visibleSuffix()).thenReturn(2);
        when(annotation.bypassForAdmin()).thenReturn(true);

        DeliveryOrderDto orderDto = new DeliveryOrderDto();
        orderDto.setCustomerTag("Player_One");

        when(proceedingJoinPoint.proceed()).thenReturn(orderDto);

        DeliveryOrderDto result = (DeliveryOrderDto) maskingAspect.maskCustomerData(proceedingJoinPoint, annotation);

        assertEquals("Pl******ne", result.getCustomerTag());
    }

    @Test
    @DisplayName("CustomerTagMaskingAspect: не маскує customerTag для ROLE_ADMIN")
    void customerTagMaskingAspect_whenAdminAndBypassEnabled_doesNotMask() throws Throwable {
        CustomerTagMaskingAspect maskingAspect = new CustomerTagMaskingAspect();

        MaskCustomerTag annotation = mock(MaskCustomerTag.class);
        when(annotation.bypassForAdmin()).thenReturn(true);

        var auth = new UsernamePasswordAuthenticationToken(
                "admin", null,
                List.of(new SimpleGrantedAuthority("ROLE_ADMIN"))
        );
        SecurityContextHolder.getContext().setAuthentication(auth);

        try {
            DeliveryOrderDto orderDto = new DeliveryOrderDto();
            orderDto.setCustomerTag("TEST_PLAYER");

            when(proceedingJoinPoint.proceed()).thenReturn(orderDto);

            DeliveryOrderDto result = (DeliveryOrderDto) maskingAspect.maskCustomerData(proceedingJoinPoint, annotation);

            assertEquals("TEST_PLAYER", result.getCustomerTag());
        } finally {
            SecurityContextHolder.clearContext();
        }
    }
}