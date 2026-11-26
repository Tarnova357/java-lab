package com.example.order.aspect;

import com.example.common.dto.DeliveryOrderDto;
import com.example.common.dto.StorageAccountDto;
import com.example.common.dto.VirtualAssetDto;
import com.example.common.enums.AccountStatus;
import com.example.order.client.CatalogClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.stereotype.Component;

@Slf4j
@Aspect
@Component
@RequiredArgsConstructor
public class ActiveStorageValidationAspect {

    private final CatalogClient catalogClient;

    @Around("@annotation(com.example.order.annotation.VerifyActiveStorage)")
    public Object validateOrderStorageAccount(ProceedingJoinPoint joinPoint) throws Throwable {
        for (Object arg : joinPoint.getArgs()) {
            if (arg instanceof DeliveryOrderDto orderDto && orderDto.getVirtualAssetId() != null) {
                VirtualAssetDto asset = catalogClient.getAssetById(orderDto.getVirtualAssetId());
                if (asset == null) {
                    throw new IllegalArgumentException(
                            "Virtual asset not found: " + orderDto.getVirtualAssetId());
                }

                if (asset.getStorageAccountId() != null) {
                    StorageAccountDto account = catalogClient.getStorageAccountById(asset.getStorageAccountId());
                    if (account != null && account.getStatus() != AccountStatus.ACTIVE) {
                        log.warn("[AOP Order Guard] Замовлення відхилено: сховище '{}' має статус {}",
                                account.getUsername(), account.getStatus());
                        throw new IllegalArgumentException(
                                "Cannot place order: storage account '" + account.getUsername() +
                                        "' is " + account.getStatus() + ". Active storage is required.");
                    }
                }
            }
        }

        return joinPoint.proceed();
    }
}