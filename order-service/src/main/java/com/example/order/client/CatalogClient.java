package com.example.order.client;

import com.example.common.dto.StorageAccountDto;
import com.example.common.dto.VirtualAssetDto;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
public class CatalogClient {

    private final RestClient restClient;

    public CatalogClient(@Value("${catalog.service.url:http://localhost:8080}") String catalogServiceUrl) {
        this.restClient = RestClient.builder()
                .baseUrl(catalogServiceUrl)
                .build();
    }

    public VirtualAssetDto getAssetById(Long assetId) {
        return restClient.get()
                .uri("/api/internal/assets/{id}", assetId)
                .retrieve()
                .body(VirtualAssetDto.class);
    }

    public StorageAccountDto getStorageAccountById(Long accountId) {
        return restClient.get()
                .uri("/api/internal/storage-accounts/{id}", accountId)
                .retrieve()
                .body(StorageAccountDto.class);
    }

    public VirtualAssetDto reserveStock(Long assetId, Long quantity) {
        return restClient.post()
                .uri(uriBuilder -> uriBuilder
                        .path("/api/internal/assets/{id}/reserve")
                        .queryParam("quantity", quantity)
                        .build(assetId))
                .retrieve()
                .body(VirtualAssetDto.class);
    }

    public VirtualAssetDto releaseStock(Long assetId, Long quantity) {
        return restClient.post()
                .uri(uriBuilder -> uriBuilder
                        .path("/api/internal/assets/{id}/release")
                        .queryParam("quantity", quantity)
                        .build(assetId))
                .retrieve()
                .body(VirtualAssetDto.class);
    }
}