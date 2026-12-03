package com.example.order.port;

public interface AssetStockPort {
    AssetStockInfo getAssetStock(Long assetId);

    record AssetStockInfo(Long assetId, String name, Long availableAmount) {
    }
}