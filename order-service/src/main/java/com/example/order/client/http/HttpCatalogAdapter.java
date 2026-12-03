package com.example.order.client.http;

import com.example.common.dto.StorageAccountDto;
import com.example.common.dto.VirtualAssetDto;
import com.example.order.exception.CatalogResourceNotFoundException;
import com.example.order.exception.CatalogServiceUnavailableException;
import com.example.order.port.CatalogPort;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClientException;

import java.util.function.Supplier;

@Slf4j
@RequiredArgsConstructor
public class HttpCatalogAdapter implements CatalogPort {

    private final CatalogHttpExchangeClient httpClient;

    @Override
    public AssetPricingInfo getAssetPricing(Long assetId) {
        VirtualAssetDto asset = executeWithExceptionTranslation(
                "Asset ID=" + assetId,
                () -> httpClient.getAssetById(assetId)
        );
        return new AssetPricingInfo(
                asset.getId(),
                asset.getPlatform(),
                asset.getUnitPrice(),
                asset.getStorageAccountId()
        );
    }

    @Override
    public AssetStockInfo getAssetStock(Long assetId) {
        VirtualAssetDto asset = executeWithExceptionTranslation(
                "Asset ID=" + assetId,
                () -> httpClient.getAssetById(assetId)
        );
        return new AssetStockInfo(
                asset.getId(),
                asset.getName(),
                asset.getAmount()
        );
    }

    @Override
    public StorageAccountStatusInfo getStorageAccountStatus(Long storageAccountId) {
        StorageAccountDto account = executeWithExceptionTranslation(
                "StorageAccount ID=" + storageAccountId,
                () -> httpClient.getStorageAccountById(storageAccountId)
        );
        return new StorageAccountStatusInfo(
                account.getId(),
                account.getUsername(),
                account.getStatus()
        );
    }

    private <T> T executeWithExceptionTranslation(String resourceLabel, Supplier<T> action) {
        try {
            T result = action.get();
            if (result == null) {
                throw new CatalogResourceNotFoundException(resourceLabel + " not found in catalog-service");
            }
            return result;
        } catch (HttpClientErrorException.NotFound ex) {
            log.warn("[HTTP Adapter] Ресурс не знайдено: {}", resourceLabel);
            throw new CatalogResourceNotFoundException(resourceLabel + " not found in catalog-service");
        } catch (RestClientException ex) {
            log.error("[HTTP Adapter] Помилка зв'язку з catalog-service для {}: {}", resourceLabel, ex.getMessage());
            throw new CatalogServiceUnavailableException(
                    "Catalog service unavailable via HTTP: " + ex.getMessage(), ex
            );
        }
    }
}