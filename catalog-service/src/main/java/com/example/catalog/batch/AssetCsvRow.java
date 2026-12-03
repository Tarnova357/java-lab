package com.example.catalog.batch;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class AssetCsvRow {
    private long lineNumber;
    private String name;
    private String assetType;
    private String amount;
    private String platform;
    private String unitPrice;
    private String storageAccountId;
}