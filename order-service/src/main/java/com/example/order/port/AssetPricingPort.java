package com.example.order.port;

public interface AssetPricingPort {
    AssetPricingInfo getAssetPricing(Long assetId);

    record AssetPricingInfo(Long assetId, String platform, Double unitPrice, Long storageAccountId) {
    }
}