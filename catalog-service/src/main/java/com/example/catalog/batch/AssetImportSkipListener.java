package com.example.catalog.batch;

import com.example.catalog.entity.VirtualAsset;
import lombok.extern.slf4j.Slf4j;
import org.springframework.batch.core.listener.SkipListener;
import org.springframework.batch.infrastructure.item.file.FlatFileParseException;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class AssetImportSkipListener implements SkipListener<AssetCsvRow, VirtualAsset> {

    @Override
    public void onSkipInRead(Throwable t) {
        if (t instanceof FlatFileParseException parseEx) {
            log.warn("[Spring Batch Skip | READ] Рядок #{}: помилка парсингу CSV — {}",
                    parseEx.getLineNumber(), parseEx.getMessage());
        } else {
            log.warn("[Spring Batch Skip | READ] Помилка читання рядка: {}", t.getMessage());
        }
    }

    @Override
    public void onSkipInProcess(AssetCsvRow item, Throwable t) {
        long line = (t instanceof CsvRowValidationException valEx) ? valEx.getLineNumber() : item.getLineNumber();
        log.warn("[Spring Batch Skip | PROCESS] Рядок #{} (name='{}'): {}",
                line, item.getName(), t.getMessage());
    }

    @Override
    public void onSkipInWrite(VirtualAsset item, Throwable t) {
        log.warn("[Spring Batch Skip | WRITE] Помилка запису активу '{}': {}",
                item.getName(), t.getMessage());
    }
}