package com.example.order.messaging;

import com.example.common.enums.AccountStatus;
import com.example.common.enums.OrderStatus;
import com.example.common.event.StorageAccountStatusChangedEvent;
import com.example.order.config.RabbitConfig;
import com.example.order.entity.DeliveryOrder;
import com.example.order.entity.ProcessedEvent;
import com.example.order.repository.DeliveryOrderRepository;
import com.example.order.repository.ProcessedEventRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

@Slf4j
@Component
@RequiredArgsConstructor
public class OrderEventConsumer {

    private final DeliveryOrderRepository orderRepository;
    private final ProcessedEventRepository processedEventRepository;

    @RabbitListener(queues = RabbitConfig.STORAGE_STATUS_CHANGED_QUEUE)
    @Transactional
    public void onStorageStatusChanged(StorageAccountStatusChangedEvent event) {
        String eventId = event.getEventId().toString();
        if (processedEventRepository.existsById(eventId)) {
            log.info("[RabbitMQ Consumer] Дублікат StorageAccountStatusChangedEvent (eventId={}) — пропуск", eventId);
            return;
        }

        if (event.getNewStatus() != AccountStatus.ACTIVE && event.getAffectedAssetIds() != null) {
            for (Long assetId : event.getAffectedAssetIds()) {
                List<DeliveryOrder> orders = orderRepository.findByVirtualAssetId(assetId);
                for (DeliveryOrder order : orders) {
                    if (order.getStatus() == OrderStatus.PENDING) {
                        order.setStatus(OrderStatus.CANCELLED);
                        orderRepository.save(order);
                        log.info("[RabbitMQ Consumer] Скасовано PENDING замовлення ID={} через статус сховища {}",
                                order.getId(), event.getNewStatus());
                    }
                }
            }
        }

        processedEventRepository.save(new ProcessedEvent(eventId, Instant.now()));
    }
}