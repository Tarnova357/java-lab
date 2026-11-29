package com.example.catalog.messaging;

import com.example.catalog.entity.ProcessedEvent;
import com.example.catalog.repository.ProcessedEventRepository;
import com.example.catalog.service.VirtualAssetService;
import com.example.common.event.OrderCancelledEvent;
import com.example.common.event.OrderCreatedEvent;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CatalogEventConsumerTest {

    @Mock
    private VirtualAssetService virtualAssetService;

    @Mock
    private ProcessedEventRepository processedEventRepository;

    @InjectMocks
    private CatalogEventConsumer consumer;

    @Test
    @DisplayName("onOrderCreated: повторна доставка тієї самої події ігнорується (ідемпотентність)")
    void onOrderCreated_duplicateEvent_processedOnlyOnce() {
        UUID eventId = UUID.randomUUID();
        OrderCreatedEvent event = new OrderCreatedEvent(eventId, 10L, 1L, 3L);

        when(processedEventRepository.existsById(eventId.toString()))
                .thenReturn(false)
                .thenReturn(true);

        consumer.onOrderCreated(event);
        consumer.onOrderCreated(event);

        verify(virtualAssetService, times(1)).reserveStock(1L, 3L);
        verify(processedEventRepository, times(1)).save(any(ProcessedEvent.class));
    }

    @Test
    @DisplayName("onOrderCancelled: повторна доставка тієї самої події ігнорується (ідемпотентність)")
    void onOrderCancelled_duplicateEvent_processedOnlyOnce() {
        UUID eventId = UUID.randomUUID();
        OrderCancelledEvent event = new OrderCancelledEvent(eventId, 10L, 1L, 3L);

        when(processedEventRepository.existsById(eventId.toString()))
                .thenReturn(false)
                .thenReturn(true);

        consumer.onOrderCancelled(event);
        consumer.onOrderCancelled(event);

        verify(virtualAssetService, times(1)).releaseStock(1L, 3L);
        verify(processedEventRepository, times(1)).save(any(ProcessedEvent.class));
    }
}