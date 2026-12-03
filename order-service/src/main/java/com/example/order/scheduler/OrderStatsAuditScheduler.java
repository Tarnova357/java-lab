package com.example.order.scheduler;

import com.example.order.repository.DeliveryOrderRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.net.InetAddress;
import java.net.UnknownHostException;

@Slf4j
@Component
@RequiredArgsConstructor
public class OrderStatsAuditScheduler {

    private final DeliveryOrderRepository orderRepository;

    @Scheduled(fixedRateString = "${order.scheduler.audit-interval-ms:15000}")
    @SchedulerLock(
            name = "orderStatsAuditTask",
            lockAtLeastFor = "PT10S",
            lockAtMostFor = "PT1M"
    )
    public void auditOrdersSnapshot() {
        long totalOrders = orderRepository.count();
        String instanceId = resolveInstanceId();
        log.info("[ShedLock Task | instance={}] Виконання запланованого аудиту замовлень. Усього в БД: {}",
                instanceId, totalOrders);
    }

    private String resolveInstanceId() {
        try {
            return InetAddress.getLocalHost().getHostName();
        } catch (UnknownHostException e) {
            return "unknown-instance";
        }
    }
}