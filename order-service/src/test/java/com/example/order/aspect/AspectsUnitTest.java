package com.example.order.aspect;

import com.example.common.dto.DeliveryOrderDto;
import com.example.common.dto.StorageAccountDto;
import com.example.common.dto.VirtualAssetDto;
import com.example.common.enums.AccountStatus;
import com.example.order.annotation.MaskCustomerTag;
import com.example.order.client.CatalogClient;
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

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AspectsUnitTest {

    @Mock
    private CatalogClient catalogClient;

    @Mock
    private ProceedingJoinPoint proceedingJoinPoint;

    @InjectMocks
    private ActiveStorageValidationAspect activeStorageValidationAspect;

    @Test
    @DisplayName("ActiveStorageValidationAspect: дозволяє замовлення, якщо сховище ACTIVE")
    void activeStorageAspect_whenAccountActive_callsProceed() throws Throwable {
        VirtualAssetDto asset = new VirtualAssetDto();
        asset.setId(10L);
        asset.setStorageAccountId(1L);

        StorageAccountDto activeAccount = new StorageAccountDto();
        activeAccount.setId(1L);
        activeAccount.setUsername("bot_active");
        activeAccount.setStatus(AccountStatus.ACTIVE);

        DeliveryOrderDto orderDto = new DeliveryOrderDto();
        orderDto.setVirtualAssetId(10L);

        when(proceedingJoinPoint.getArgs()).thenReturn(new Object[]{orderDto});
        when(catalogClient.getAssetById(10L)).thenReturn(asset);
        when(catalogClient.getStorageAccountById(1L)).thenReturn(activeAccount);
        when(proceedingJoinPoint.proceed()).thenReturn(orderDto);

        Object result = activeStorageValidationAspect.validateOrderStorageAccount(proceedingJoinPoint);

        assertEquals(orderDto, result);
        verify(proceedingJoinPoint, times(1)).proceed();
    }

    @Test
    @DisplayName("ActiveStorageValidationAspect: блокує замовлення, якщо сховище FROZEN")
    void activeStorageAspect_whenAccountFrozen_throwsExceptionAndSkipsProceed() throws Throwable {
        VirtualAssetDto asset = new VirtualAssetDto();
        asset.setId(10L);
        asset.setStorageAccountId(1L);

        StorageAccountDto frozenAccount = new StorageAccountDto();
        frozenAccount.setId(1L);
        frozenAccount.setUsername("bot_frozen");
        frozenAccount.setStatus(AccountStatus.FROZEN);

        DeliveryOrderDto orderDto = new DeliveryOrderDto();
        orderDto.setVirtualAssetId(10L);

        when(proceedingJoinPoint.getArgs()).thenReturn(new Object[]{orderDto});
        when(catalogClient.getAssetById(10L)).thenReturn(asset);
        when(catalogClient.getStorageAccountById(1L)).thenReturn(frozenAccount);

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> activeStorageValidationAspect.validateOrderStorageAccount(proceedingJoinPoint));

        assertTrue(ex.getMessage().contains("FROZEN"));
        verify(proceedingJoinPoint, never()).proceed();
    }

    @Test
    @DisplayName("IdempotencyAspect: при дублікаті ключа повертає кеш")
    void idempotencyAspect_whenDuplicateKey_returnsCachedAndSkipsSecondProceed() throws Throwable {
        IdempotencyAspect idempotencyAspect = new IdempotencyAspect();

        DeliveryOrderDto inputDto = new DeliveryOrderDto();
        inputDto.setCustomerTag("Player_One");

        DeliveryOrderDto expectedResponse = new DeliveryOrderDto();
        expectedResponse.setId(100L);
        expectedResponse.setCustomerTag("Player_One");

        when(proceedingJoinPoint.getArgs()).thenReturn(new Object[]{inputDto, "idem-key-777"});
        when(proceedingJoinPoint.proceed()).thenReturn(expectedResponse);

        Object firstResult = idempotencyAspect.enforceIdempotency(proceedingJoinPoint);
        Object secondResult = idempotencyAspect.enforceIdempotency(proceedingJoinPoint);

        assertSame(expectedResponse, firstResult);
        assertSame(expectedResponse, secondResult);
        verify(proceedingJoinPoint, times(1)).proceed();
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