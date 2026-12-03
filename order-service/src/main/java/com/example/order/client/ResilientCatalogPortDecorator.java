package com.example.order.client;

import com.example.order.exception.CatalogCircuitOpenException;
import com.example.order.port.CatalogPort;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@RequiredArgsConstructor
public class ResilientCatalogPortDecorator implements CatalogPort {

    private static final String INSTANCE_NAME = "catalogService";

    private final CatalogPort delegate;

    @Override
    @Retry(name = INSTANCE_NAME)
    @CircuitBreaker(name = INSTANCE_NAME, fallbackMethod = "getAssetPricingFallback")
    public AssetPricingInfo getAssetPricing(Long assetId) {
        return delegate.getAssetPricing(assetId);
    }

    @Override
    @Retry(name = INSTANCE_NAME)
    @CircuitBreaker(name = INSTANCE_NAME, fallbackMethod = "getAssetStockFallback")
    public AssetStockInfo getAssetStock(Long assetId) {
        return delegate.getAssetStock(assetId);
    }

    @Override
    @Retry(name = INSTANCE_NAME)
    @CircuitBreaker(name = INSTANCE_NAME, fallbackMethod = "getStorageAccountStatusFallback")
    public StorageAccountStatusInfo getStorageAccountStatus(Long storageAccountId) {
        return delegate.getStorageAccountStatus(storageAccountId);
    }

    @SuppressWarnings("unused")
    private AssetPricingInfo getAssetPricingFallback(Long assetId, CallNotPermittedException ex) {
        log.warn("[Resilience4j Fallback] Виклик getAssetPricing({}) відхилено — Circuit Breaker у стані OPEN", assetId);
        throw new CatalogCircuitOpenException(
                "Catalog service circuit breaker is OPEN. Request for asset pricing (id=" + assetId + ") was rejected without calling catalog-service.",
                ex
        );
    }

    @SuppressWarnings("unused")
    private AssetStockInfo getAssetStockFallback(Long assetId, CallNotPermittedException ex) {
        log.warn("[Resilience4j Fallback] Виклик getAssetStock({}) відхилено — Circuit Breaker у стані OPEN", assetId);
        throw new CatalogCircuitOpenException(
                "Catalog service circuit breaker is OPEN. Request for asset stock (id=" + assetId + ") was rejected without calling catalog-service.",
                ex
        );
    }

    @SuppressWarnings("unused")
    private StorageAccountStatusInfo getStorageAccountStatusFallback(Long storageAccountId, CallNotPermittedException ex) {
        log.warn("[Resilience4j Fallback] Виклик getStorageAccountStatus({}) відхилено — Circuit Breaker у стані OPEN", storageAccountId);
        throw new CatalogCircuitOpenException(
                "Catalog service circuit breaker is OPEN. Request for storage account status (id=" + storageAccountId + ") was rejected without calling catalog-service.",
                ex
        );
    }
}