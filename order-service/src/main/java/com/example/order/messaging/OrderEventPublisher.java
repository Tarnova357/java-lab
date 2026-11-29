package com.example.order.messaging;

import com.example.common.event.OrderCancelledEvent;
import com.example.common.event.OrderCreatedEvent;
import com.example.order.config.RabbitConfig;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Slf4j
@Component
@RequiredArgsConstructor
public class OrderEventPublisher {

    private final RabbitTemplate rabbitTemplate;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void handleOrderCreated(OrderCreatedEvent event) {
        log.info("[RabbitMQ Producer] Публікація OrderCreatedEvent (eventId={}, orderId={})",
                event.getEventId(), event.getOrderId());
        rabbitTemplate.convertAndSend(
                RabbitConfig.EXCHANGE_NAME,
                RabbitConfig.ROUTING_ORDER_CREATED,
                event
        );
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void handleOrderCancelled(OrderCancelledEvent event) {
        log.info("[RabbitMQ Producer] Публікація OrderCancelledEvent (eventId={}, orderId={})",
                event.getEventId(), event.getOrderId());
        rabbitTemplate.convertAndSend(
                RabbitConfig.EXCHANGE_NAME,
                RabbitConfig.ROUTING_ORDER_CANCELLED,
                event
        );
    }
}