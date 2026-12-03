package com.example.order.client.http;

import com.example.common.dto.StorageAccountDto;
import com.example.common.dto.VirtualAssetDto;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.service.annotation.GetExchange;
import org.springframework.web.service.annotation.HttpExchange;

@HttpExchange("/api/internal")
public interface CatalogHttpExchangeClient {

    @GetExchange("/assets/{id}")
    VirtualAssetDto getAssetById(@PathVariable("id") Long assetId);

    @GetExchange("/storage-accounts/{id}")
    StorageAccountDto getStorageAccountById(@PathVariable("id") Long accountId);
}