package com.example.order.scheduler;

import com.example.order.config.SchedulerLockConfig;
import com.example.order.repository.DeliveryOrderRepository;
import net.javacrumbs.shedlock.core.LockProvider;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.scheduling.annotation.Scheduled;

import javax.sql.DataSource;
import java.lang.reflect.Method;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ShedLockSchedulerTest {

    @Test
    @DisplayName("1. SchedulerLockConfig створює JdbcTemplateLockProvider")
    void schedulerLockConfig_createsLockProviderBean() {
        SchedulerLockConfig config = new SchedulerLockConfig();
        DataSource dataSource = mock(DataSource.class);

        LockProvider provider = config.lockProvider(dataSource);

        assertNotNull(provider);
    }

    @Test
    @DisplayName("2. OrderStatsAuditScheduler захищений анотаціями @Scheduled та @SchedulerLock")
    void auditScheduler_hasScheduledAndSchedulerLockAnnotations() throws NoSuchMethodException {
        Method method = OrderStatsAuditScheduler.class.getMethod("auditOrdersSnapshot");

        assertTrue(method.isAnnotationPresent(Scheduled.class));
        assertTrue(method.isAnnotationPresent(SchedulerLock.class));

        SchedulerLock lock = method.getAnnotation(SchedulerLock.class);
        assertEquals("orderStatsAuditTask", lock.name());
        assertEquals("PT10S", lock.lockAtLeastFor());
        assertEquals("PT1M", lock.lockAtMostFor());

        DeliveryOrderRepository repo = mock(DeliveryOrderRepository.class);
        when(repo.count()).thenReturn(7L);

        OrderStatsAuditScheduler scheduler = new OrderStatsAuditScheduler(repo);
        assertDoesNotThrow(scheduler::auditOrdersSnapshot);
        verify(repo, times(1)).count();
    }
}