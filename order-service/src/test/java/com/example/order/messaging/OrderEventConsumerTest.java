package com.example.order.messaging;

import com.example.common.enums.AccountStatus;
import com.example.common.enums.OrderStatus;
import com.example.common.event.StorageAccountStatusChangedEvent;
import com.example.order.entity.DeliveryOrder;
import com.example.order.entity.ProcessedEvent;
import com.example.order.repository.DeliveryOrderRepository;
import com.example.order.repository.ProcessedEventRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OrderEventConsumerTest {

    @Mock
    private DeliveryOrderRepository orderRepository;

    @Mock
    private ProcessedEventRepository processedEventRepository;

    @InjectMocks
    private OrderEventConsumer consumer;

    @Test
    @DisplayName("onStorageStatusChanged: повторна доставка події не змінює стан повторно (ідемпотентність)")
    void onStorageStatusChanged_duplicateEvent_processedOnlyOnce() {
        UUID eventId = UUID.randomUUID();
        StorageAccountStatusChangedEvent event = new StorageAccountStatusChangedEvent(
                eventId, 5L, AccountStatus.FROZEN, List.of(100L)
        );

        DeliveryOrder pendingOrder = new DeliveryOrder();
        pendingOrder.setId(1L);
        pendingOrder.setVirtualAssetId(100L);
        pendingOrder.setStatus(OrderStatus.PENDING);

        when(processedEventRepository.existsById(eventId.toString()))
                .thenReturn(false)
                .thenReturn(true);
        when(orderRepository.findByVirtualAssetId(100L)).thenReturn(List.of(pendingOrder));

        consumer.onStorageStatusChanged(event);
        consumer.onStorageStatusChanged(event);

        assertEquals(OrderStatus.CANCELLED, pendingOrder.getStatus());
        verify(orderRepository, times(1)).save(pendingOrder);
        verify(processedEventRepository, times(1)).save(any(ProcessedEvent.class));
    }
}