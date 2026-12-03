package com.example.order.aspect;

import com.example.common.dto.DeliveryOrderDto;
import com.example.common.enums.AccountStatus;
import com.example.order.port.AssetPricingPort;
import com.example.order.port.StorageAccountStatusPort;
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

    private final AssetPricingPort assetPricingPort;
    private final StorageAccountStatusPort storageAccountStatusPort;

    @Around("@annotation(com.example.order.annotation.VerifyActiveStorage)")
    public Object validateOrderStorageAccount(ProceedingJoinPoint joinPoint) throws Throwable {
        for (Object arg : joinPoint.getArgs()) {
            if (arg instanceof DeliveryOrderDto orderDto && orderDto.getVirtualAssetId() != null) {
                AssetPricingPort.AssetPricingInfo asset = assetPricingPort.getAssetPricing(orderDto.getVirtualAssetId());

                if (asset.storageAccountId() != null) {
                    StorageAccountStatusPort.StorageAccountStatusInfo account =
                            storageAccountStatusPort.getStorageAccountStatus(asset.storageAccountId());
                    if (account.status() != AccountStatus.ACTIVE) {
                        log.warn("[AOP Order Guard] Замовлення відхилено: сховище '{}' має статус {}",
                                account.username(), account.status());
                        throw new IllegalArgumentException(
                                "Cannot place order: storage account '" + account.username() +
                                        "' is " + account.status() + ". Active storage is required.");
                    }
                }
            }
        }

        return joinPoint.proceed();
    }
}