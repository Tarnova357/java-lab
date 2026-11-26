package com.example.order.scheduler;

import com.example.common.enums.OrderStatus;
import com.example.order.client.CatalogClient;
import com.example.order.config.OrderQuartzConfig;
import com.example.order.entity.DeliveryOrder;
import com.example.order.repository.DeliveryOrderRepository;
import com.example.order.scheduler.job.PendingOrdersExpirationJob;
import com.example.order.service.OrderMaintenanceService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.quartz.CronTrigger;
import org.quartz.DisallowConcurrentExecution;
import org.quartz.JobDataMap;
import org.quartz.JobDetail;
import org.quartz.JobExecutionContext;
import org.quartz.JobExecutionException;
import org.quartz.SimpleTrigger;
import org.quartz.Trigger;

import java.util.ArrayList;
import java.util.List;
import java.util.TimeZone;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.*;

class OrderQuartzTest {

    private final OrderQuartzConfig config = new OrderQuartzConfig();

    @Test
    @DisplayName("1. Завдання та тригери мають явні назви, групи та пов'язані через JobKey")
    void jobsAndTriggers_haveExplicitNamesGroupsAndJobKeys() {
        JobDetail expirationJob = config.pendingOrdersExpirationJobDetail();
        Trigger frequentTrigger = config.frequentOrderExpirationTrigger(expirationJob);
        Trigger nightlyTrigger = config.nightlyDeepOrderCleanupTrigger(expirationJob);

        assertEquals("pendingOrdersExpirationJob", expirationJob.getKey().getName());
        assertEquals(OrderQuartzConfig.GROUP_ORDERS, expirationJob.getKey().getGroup());
        assertEquals(expirationJob.getKey(), frequentTrigger.getJobKey());
        assertEquals(expirationJob.getKey(), nightlyTrigger.getJobKey());
        assertNotEquals(frequentTrigger.getKey(), nightlyTrigger.getKey());
    }

    @Test
    @DisplayName("2. Параметри тригера мають пріоритет над значеннями JobDetail")
    void jobDataMapMerge_triggerOverridesJobDefaultsAndKeepsUnspecified() {
        JobDetail expirationJob = config.pendingOrdersExpirationJobDetail();
        Trigger frequentTrigger = config.frequentOrderExpirationTrigger(expirationJob);

        JobDataMap merged = new JobDataMap();
        merged.putAll(expirationJob.getJobDataMap());
        merged.putAll(frequentTrigger.getJobDataMap());

        assertEquals(30, merged.getInt(PendingOrdersExpirationJob.KEY_MAX_AGE_MINUTES));
        assertEquals(50, merged.getInt(PendingOrdersExpirationJob.KEY_BATCH_LIMIT));
    }

    @Test
    @DisplayName("3. Відсутній ключ у JobDataMap викликає JobExecutionException")
    void missingJobDataKey_throwsExplicitException() {
        OrderMaintenanceService maintenanceService = mock(OrderMaintenanceService.class);
        PendingOrdersExpirationJob job = new PendingOrdersExpirationJob(maintenanceService);

        JobExecutionContext context = mock(JobExecutionContext.class);
        JobDataMap invalidMap = new JobDataMap();
        invalidMap.put("wrongKey", 10);
        when(context.getMergedJobDataMap()).thenReturn(invalidMap);

        JobExecutionException ex = assertThrows(JobExecutionException.class, () -> job.execute(context));
        assertFalse(ex.refireImmediately());
        verifyNoInteractions(maintenanceService);
    }

    @Test
    @DisplayName("4. Misfire інструкції, часовий пояс та @DisallowConcurrentExecution")
    void triggersAndJob_configuredProperly() {
        JobDetail expirationJob = config.pendingOrdersExpirationJobDetail();
        SimpleTrigger frequentTrigger = (SimpleTrigger) config.frequentOrderExpirationTrigger(expirationJob);
        CronTrigger nightlyTrigger = (CronTrigger) config.nightlyDeepOrderCleanupTrigger(expirationJob);

        assertTrue(PendingOrdersExpirationJob.class.isAnnotationPresent(DisallowConcurrentExecution.class));
        assertEquals(SimpleTrigger.MISFIRE_INSTRUCTION_RESCHEDULE_NEXT_WITH_REMAINING_COUNT,
                frequentTrigger.getMisfireInstruction());
        assertEquals(CronTrigger.MISFIRE_INSTRUCTION_DO_NOTHING, nightlyTrigger.getMisfireInstruction());
        assertEquals("Europe/Kyiv", nightlyTrigger.getTimeZone().getID());
        assertEquals("GMT", TimeZone.getTimeZone("Unknown/Invalid_Zone").getID());
    }

    @Test
    @DisplayName("5. Повторний запуск OrderMaintenanceService є ідемпотентним і викликає CatalogClient один раз")
    void maintenanceService_isIdempotentOnRepeatedRuns() {
        DeliveryOrderRepository orderRepo = mock(DeliveryOrderRepository.class);
        CatalogClient catalogClient = mock(CatalogClient.class);

        DeliveryOrder pendingOrder = new DeliveryOrder();
        pendingOrder.setId(100L);
        pendingOrder.setStatus(OrderStatus.PENDING);
        pendingOrder.setQuantity(3L);
        pendingOrder.setVirtualAssetId(1L);

        List<DeliveryOrder> dbState = new ArrayList<>(List.of(pendingOrder));
        when(orderRepo.findAll()).thenReturn(dbState);

        OrderMaintenanceService service = new OrderMaintenanceService(orderRepo, catalogClient);

        int firstRunChanged = service.cancelStalePendingOrders(30, 50);
        int secondRunChanged = service.cancelStalePendingOrders(30, 50);

        assertEquals(1, firstRunChanged);
        assertEquals(0, secondRunChanged);
        assertEquals(OrderStatus.CANCELLED, pendingOrder.getStatus());
        verify(catalogClient, times(1)).releaseStock(1L, 3L);
    }

    @Test
    @DisplayName("6. Збій виконання обмежує кількість повторних спроб")
    void failedJobExecution_retriesUpToMaxRetriesAndStops() {
        OrderMaintenanceService maintenanceService = mock(OrderMaintenanceService.class);
        when(maintenanceService.cancelStalePendingOrders(anyInt(), anyInt()))
                .thenThrow(new RuntimeException("Database connection lost"));

        PendingOrdersExpirationJob job = new PendingOrdersExpirationJob(maintenanceService);
        JobDataMap validMap = new JobDataMap();
        validMap.put(PendingOrdersExpirationJob.KEY_MAX_AGE_MINUTES, 30);
        validMap.put(PendingOrdersExpirationJob.KEY_BATCH_LIMIT, 50);

        JobExecutionContext context = mock(JobExecutionContext.class);
        when(context.getMergedJobDataMap()).thenReturn(validMap);

        when(context.getRefireCount()).thenReturn(0);
        JobExecutionException firstEx = assertThrows(JobExecutionException.class, () -> job.execute(context));
        assertTrue(firstEx.refireImmediately());

        when(context.getRefireCount()).thenReturn(PendingOrdersExpirationJob.MAX_RETRIES);
        JobExecutionException finalEx = assertThrows(JobExecutionException.class, () -> job.execute(context));
        assertFalse(finalEx.refireImmediately());
    }
}