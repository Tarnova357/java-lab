package com.example.catalog.scheduler;

import com.example.catalog.config.CatalogQuartzConfig;
import com.example.catalog.entity.VirtualAsset;
import com.example.catalog.repository.VirtualAssetRepository;
import com.example.catalog.scheduler.job.StorageInventoryReportJob;
import com.example.catalog.service.InventoryReportService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.quartz.CronTrigger;
import org.quartz.DisallowConcurrentExecution;
import org.quartz.JobDetail;
import org.springframework.test.util.ReflectionTestUtils;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CatalogQuartzTest {

    private final CatalogQuartzConfig config = new CatalogQuartzConfig();

    @Test
    @DisplayName("StorageInventoryReportJob: конфігурація тригера, misfire та часового поясу Europe/Kyiv")
    void reportJobAndTrigger_configuredCorrectly() {
        JobDetail reportJob = config.storageInventoryReportJobDetail();
        CronTrigger reportTrigger = (CronTrigger) config.dailyInventoryReportTrigger(reportJob);

        assertEquals("storageInventoryReportJob", reportJob.getKey().getName());
        assertEquals(CatalogQuartzConfig.GROUP_REPORTS, reportJob.getKey().getGroup());
        assertEquals(reportJob.getKey(), reportTrigger.getJobKey());
        assertEquals(CronTrigger.MISFIRE_INSTRUCTION_FIRE_ONCE_NOW, reportTrigger.getMisfireInstruction());
        assertEquals("Europe/Kyiv", reportTrigger.getTimeZone().getID());
        assertTrue(StorageInventoryReportJob.class.isAnnotationPresent(DisallowConcurrentExecution.class));
    }

    @Test
    @DisplayName("InventoryReportService: ідемпотентна генерація звіту (@TempDir)")
    void inventoryReportService_isIdempotent(@TempDir Path tempDir) {
        VirtualAssetRepository assetRepo = mock(VirtualAssetRepository.class);
        VirtualAsset asset = new VirtualAsset();
        asset.setName("AK-47 Redline");
        asset.setAmount(3L);
        when(assetRepo.findAll()).thenReturn(List.of(asset));

        InventoryReportService reportService = new InventoryReportService(assetRepo);
        ReflectionTestUtils.setField(reportService, "reportsDirectory", tempDir.toString());

        assertTrue(reportService.generateDailyInventoryReport(5, "Europe/Kyiv", false));
        assertFalse(reportService.generateDailyInventoryReport(5, "Europe/Kyiv", false));
    }
}