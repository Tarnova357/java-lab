package com.example.catalog.batch;

import com.example.catalog.entity.StorageAccount;
import com.example.catalog.entity.VirtualAsset;
import com.example.catalog.repository.StorageAccountRepository;
import com.example.catalog.repository.VirtualAssetRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.batch.infrastructure.item.ItemProcessor;
import org.springframework.stereotype.Component;

import java.util.Objects;
import java.util.Optional;

@Component
@RequiredArgsConstructor
public class AssetCsvItemProcessor implements ItemProcessor<AssetCsvRow, VirtualAsset> {

    private final VirtualAssetRepository assetRepository;
    private final StorageAccountRepository accountRepository;

    @Override
    public VirtualAsset process(AssetCsvRow row) {
        long line = row.getLineNumber();

        if (row.getName() == null || row.getName().isBlank()) {
            throw new CsvRowValidationException(line, "Порожня назва активу (name)");
        }
        if (row.getAssetType() == null || row.getAssetType().isBlank()) {
            throw new CsvRowValidationException(line, "Порожній тип активу (assetType)");
        }
        if (row.getPlatform() == null || row.getPlatform().isBlank()) {
            throw new CsvRowValidationException(line, "Порожня платформа (platform)");
        }

        long amount;
        double unitPrice;
        long storageAccountId;
        try {
            amount = Long.parseLong(row.getAmount().trim());
            unitPrice = Double.parseDouble(row.getUnitPrice().trim());
            storageAccountId = Long.parseLong(row.getStorageAccountId().trim());
        } catch (Exception ex) {
            throw new CsvRowValidationException(line, "Некоректний числовий формат (amount, unitPrice або storageAccountId)");
        }

        if (amount < 1) {
            throw new CsvRowValidationException(line, "Кількість (amount) має бути >= 1, отримано: " + amount);
        }
        if (unitPrice < 0) {
            throw new CsvRowValidationException(line, "Ціна (unitPrice) не може бути від'ємною: " + unitPrice);
        }

        StorageAccount account = accountRepository.findById(storageAccountId)
                .orElseThrow(() -> new CsvRowValidationException(
                        line, "Акаунт сховища з ID=" + storageAccountId + " не існує"));

        String normalizedPlatform = row.getPlatform().trim().toUpperCase();
        if (!account.getPlatform().equalsIgnoreCase(normalizedPlatform)) {
            throw new CsvRowValidationException(
                    line, "Платформа активу (" + normalizedPlatform + ") не збігається з платформою сховища (" + account.getPlatform() + ")");
        }

        String trimmedName = row.getName().trim();
        String trimmedType = row.getAssetType().trim();

        Optional<VirtualAsset> existingOpt = assetRepository.findByNameAndStorageAccountId(trimmedName, storageAccountId);
        if (existingOpt.isPresent()) {
            VirtualAsset existing = existingOpt.get();
            boolean unchanged = Objects.equals(existing.getAssetType(), trimmedType)
                    && Objects.equals(existing.getAmount(), amount)
                    && Objects.equals(existing.getPlatform(), normalizedPlatform)
                    && Double.compare(existing.getUnitPrice(), unitPrice) == 0;

            if (unchanged) {
                return null;
            }

            existing.setAssetType(trimmedType);
            existing.setAmount(amount);
            existing.setPlatform(normalizedPlatform);
            existing.setUnitPrice(unitPrice);
            return existing;
        }

        VirtualAsset created = new VirtualAsset();
        created.setName(trimmedName);
        created.setAssetType(trimmedType);
        created.setAmount(amount);
        created.setPlatform(normalizedPlatform);
        created.setUnitPrice(unitPrice);
        created.setStorageAccount(account);
        return created;
    }
}