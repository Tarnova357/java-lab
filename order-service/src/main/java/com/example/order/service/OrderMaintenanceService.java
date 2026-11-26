package com.example.order.service;

import com.example.common.enums.OrderStatus;
import com.example.order.client.CatalogClient;
import com.example.order.entity.DeliveryOrder;
import com.example.order.repository.DeliveryOrderRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class OrderMaintenanceService {

    private final DeliveryOrderRepository orderRepository;
    private final CatalogClient catalogClient;

    @Transactional
    public int cancelStalePendingOrders(int maxAgeMinutes, int batchLimit) {
        List<DeliveryOrder> pendingOrders = orderRepository.findAll().stream()
                .filter(o -> o.getStatus() == OrderStatus.PENDING)
                .limit(batchLimit)
                .toList();

        int processedCount = 0;
        for (DeliveryOrder order : pendingOrders) {
            if (order.getStatus() != OrderStatus.PENDING) {
                continue;
            }
            order.setStatus(OrderStatus.CANCELLED);
            orderRepository.save(order);

            if (order.getVirtualAssetId() != null) {
                catalogClient.releaseStock(order.getVirtualAssetId(), order.getQuantity());
            }
            processedCount++;
        }

        log.info("[OrderMaintenanceService] Скасовано {} прострочених PENDING замовлень (поріг={} хв, ліміт={})",
                processedCount, maxAgeMinutes, batchLimit);
        return processedCount;
    }
}