package com.example.catalog.messaging;

import com.example.catalog.config.RabbitConfig;
import com.example.common.event.StorageAccountStatusChangedEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Slf4j
@Component
@RequiredArgsConstructor
public class CatalogEventPublisher {

    private final RabbitTemplate rabbitTemplate;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void handleStorageStatusChanged(StorageAccountStatusChangedEvent event) {
        log.info("[RabbitMQ Producer] Публікація StorageAccountStatusChangedEvent (eventId={}, accountId={}, status={})",
                event.getEventId(), event.getStorageAccountId(), event.getNewStatus());
        rabbitTemplate.convertAndSend(
                RabbitConfig.EXCHANGE_NAME,
                RabbitConfig.ROUTING_STORAGE_STATUS_CHANGED,
                event
        );
    }
}