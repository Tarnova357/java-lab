package com.example.catalog.messaging;

import com.example.catalog.config.RabbitConfig;
import com.example.catalog.entity.ProcessedEvent;
import com.example.catalog.repository.ProcessedEventRepository;
import com.example.catalog.service.VirtualAssetService;
import com.example.common.event.OrderCancelledEvent;
import com.example.common.event.OrderCreatedEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

@Slf4j
@Component
@RequiredArgsConstructor
public class CatalogEventConsumer {

    private final VirtualAssetService virtualAssetService;
    private final ProcessedEventRepository processedEventRepository;

    @RabbitListener(queues = RabbitConfig.ORDER_CREATED_QUEUE)
    @Transactional
    public void onOrderCreated(OrderCreatedEvent event) {
        String eventId = event.getEventId().toString();
        if (processedEventRepository.existsById(eventId)) {
            log.info("[RabbitMQ Consumer] Дублікат OrderCreatedEvent (eventId={}) — пропуск", eventId);
            return;
        }

        virtualAssetService.reserveStock(event.getVirtualAssetId(), event.getQuantity());
        processedEventRepository.save(new ProcessedEvent(eventId, Instant.now()));
        log.info("[RabbitMQ Consumer] Зарезервовано {} од. активу ID={} для замовлення ID={}",
                event.getQuantity(), event.getVirtualAssetId(), event.getOrderId());
    }

    @RabbitListener(queues = RabbitConfig.ORDER_CANCELLED_QUEUE)
    @Transactional
    public void onOrderCancelled(OrderCancelledEvent event) {
        String eventId = event.getEventId().toString();
        if (processedEventRepository.existsById(eventId)) {
            log.info("[RabbitMQ Consumer] Дублікат OrderCancelledEvent (eventId={}) — пропуск", eventId);
            return;
        }

        virtualAssetService.releaseStock(event.getVirtualAssetId(), event.getQuantity());
        processedEventRepository.save(new ProcessedEvent(eventId, Instant.now()));
        log.info("[RabbitMQ Consumer] Повернуто {} од. активу ID={} після скасування замовлення ID={}",
                event.getQuantity(), event.getVirtualAssetId(), event.getOrderId());
    }
}