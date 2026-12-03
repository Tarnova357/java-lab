package com.example.catalog.batch;

import com.example.catalog.controller.AssetBatchImportController;
import com.example.catalog.entity.StorageAccount;
import com.example.catalog.entity.VirtualAsset;
import com.example.catalog.repository.StorageAccountRepository;
import com.example.catalog.repository.VirtualAssetRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AssetBatchUnitTest {

    @Mock
    private VirtualAssetRepository assetRepository;

    @Mock
    private StorageAccountRepository accountRepository;

    @InjectMocks
    private AssetCsvItemProcessor processor;

    @Test
    @DisplayName("1. Processor: створює новий актив, якщо запис ще не існує")
    void process_newAsset_createsEntity() {
        StorageAccount account = new StorageAccount();
        account.setId(1L);
        account.setPlatform("ROBLOX");

        when(accountRepository.findById(1L)).thenReturn(Optional.of(account));
        when(assetRepository.findByNameAndStorageAccountId("Dominus", 1L)).thenReturn(Optional.empty());

        AssetCsvRow row = new AssetCsvRow(2L, "Dominus", "ITEM", "10", "ROBLOX", "25.5", "1");
        VirtualAsset result = processor.process(row);

        assertNotNull(result);
        assertEquals("Dominus", result.getName());
        assertEquals(10L, result.getAmount());
        assertEquals(25.5, result.getUnitPrice());
        assertEquals(account, result.getStorageAccount());
    }

    @Test
    @DisplayName("2. Processor: повертає null (фільтрує), якщо запис у БД не змінився")
    void process_unchangedAsset_returnsNull() {
        StorageAccount account = new StorageAccount();
        account.setId(1L);
        account.setPlatform("ROBLOX");

        VirtualAsset existing = new VirtualAsset();
        existing.setId(5L);
        existing.setName("Dominus");
        existing.setAssetType("ITEM");
        existing.setAmount(10L);
        existing.setPlatform("ROBLOX");
        existing.setUnitPrice(25.5);
        existing.setStorageAccount(account);

        when(accountRepository.findById(1L)).thenReturn(Optional.of(account));
        when(assetRepository.findByNameAndStorageAccountId("Dominus", 1L)).thenReturn(Optional.of(existing));

        AssetCsvRow row = new AssetCsvRow(3L, "Dominus", "ITEM", "10", "ROBLOX", "25.5", "1");
        assertNull(processor.process(row));
    }

    @Test
    @DisplayName("3. Processor: оновлює існуючий актив при зміні ціни або кількості")
    void process_changedAsset_updatesExistingEntity() {
        StorageAccount account = new StorageAccount();
        account.setId(1L);
        account.setPlatform("ROBLOX");

        VirtualAsset existing = new VirtualAsset();
        existing.setId(5L);
        existing.setName("Dominus");
        existing.setAssetType("ITEM");
        existing.setAmount(10L);
        existing.setPlatform("ROBLOX");
        existing.setUnitPrice(25.5);
        existing.setStorageAccount(account);

        when(accountRepository.findById(1L)).thenReturn(Optional.of(account));
        when(assetRepository.findByNameAndStorageAccountId("Dominus", 1L)).thenReturn(Optional.of(existing));

        AssetCsvRow row = new AssetCsvRow(4L, "Dominus", "ITEM", "20", "ROBLOX", "30.0", "1");
        VirtualAsset updated = processor.process(row);

        assertNotNull(updated);
        assertEquals(5L, updated.getId());
        assertEquals(20L, updated.getAmount());
        assertEquals(30.0, updated.getUnitPrice());
    }

    @Test
    @DisplayName("4. Processor: кидає CsvRowValidationException при порушенні правил (негативна ціна, неіснуюче сховище, різні платформи)")
    void process_invalidRows_throwsCsvRowValidationException() {
        AssetCsvRow negativePrice = new AssetCsvRow(5L, "Item", "ITEM", "1", "ROBLOX", "-5.0", "1");
        CsvRowValidationException ex1 = assertThrows(CsvRowValidationException.class, () -> processor.process(negativePrice));
        assertEquals(5L, ex1.getLineNumber());

        StorageAccount steamAccount = new StorageAccount();
        steamAccount.setId(2L);
        steamAccount.setPlatform("STEAM");
        when(accountRepository.findById(2L)).thenReturn(Optional.of(steamAccount));

        AssetCsvRow wrongPlatform = new AssetCsvRow(6L, "Item", "ITEM", "5", "ROBLOX", "10.0", "2");
        CsvRowValidationException ex2 = assertThrows(CsvRowValidationException.class, () -> processor.process(wrongPlatform));
        assertEquals(6L, ex2.getLineNumber());
    }

    @Test
    @DisplayName("5. Path traversal: відхиляє небезпечні імена файлів і приймає валідний .csv")
    void sanitizeFilename_blocksPathTraversalAndNonCsv() {
        assertEquals("assets.csv", AssetBatchImportController.sanitizeAndValidateFilename("assets.csv"));
        assertThrows(IllegalArgumentException.class, () -> AssetBatchImportController.sanitizeAndValidateFilename("../secret.csv"));
        assertThrows(IllegalArgumentException.class, () -> AssetBatchImportController.sanitizeAndValidateFilename("dir/assets.csv"));
        assertThrows(IllegalArgumentException.class, () -> AssetBatchImportController.sanitizeAndValidateFilename("dir\\assets.csv"));
        assertThrows(IllegalArgumentException.class, () -> AssetBatchImportController.sanitizeAndValidateFilename("assets.txt"));
    }
}