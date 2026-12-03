package com.example.order.service;

import com.example.common.dto.DeliveryOrderDto;
import com.example.common.enums.AccountStatus;
import com.example.common.enums.OrderStatus;
import com.example.common.event.OrderCancelledEvent;
import com.example.common.event.OrderCreatedEvent;
import com.example.order.entity.DeliveryOrder;
import com.example.order.mapper.DeliveryOrderMapper;
import com.example.order.port.AssetPricingPort;
import com.example.order.port.AssetStockPort;
import com.example.order.port.StorageAccountStatusPort;
import com.example.order.repository.DeliveryOrderRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DeliveryOrderServiceTest {

    @Mock
    private DeliveryOrderRepository orderRepository;

    @Mock
    private AssetPricingPort assetPricingPort;

    @Mock
    private AssetStockPort assetStockPort;

    @Mock
    private StorageAccountStatusPort storageAccountStatusPort;

    @Mock
    private DeliveryOrderMapper mapper;

    @Mock
    private OrderLogisticsAsyncService asyncLogisticsService;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @InjectMocks
    private DeliveryOrderService orderService;

    @Test
    @DisplayName("create: зберігає замовлення, публікує OrderCreatedEvent")
    void create_validRequest_savesOrderAndPublishesEvent() {
        DeliveryOrderDto inputDto = new DeliveryOrderDto();
        inputDto.setVirtualAssetId(1L);
        inputDto.setQuantity(3L);
        inputDto.setCustomerTag("Player1");
        inputDto.setPlatform("ROBLOX");
        inputDto.setTotalPrice(15.0);

        DeliveryOrder entity = new DeliveryOrder();
        entity.setCustomerTag("Player1");
        entity.setQuantity(3L);

        DeliveryOrder savedEntity = new DeliveryOrder();
        savedEntity.setId(100L);
        savedEntity.setStatus(OrderStatus.PENDING);
        savedEntity.setPlatform("ROBLOX");
        savedEntity.setTotalPrice(15.0);
        savedEntity.setQuantity(3L);
        savedEntity.setVirtualAssetId(1L);

        DeliveryOrderDto expectedDto = new DeliveryOrderDto();
        expectedDto.setId(100L);
        expectedDto.setStatus(OrderStatus.PENDING);
        expectedDto.setPlatform("ROBLOX");
        expectedDto.setTotalPrice(15.0);
        expectedDto.setVirtualAssetId(1L);

        when(mapper.toEntity(inputDto)).thenReturn(entity);
        when(orderRepository.save(entity)).thenReturn(savedEntity);
        when(mapper.toDto(savedEntity)).thenReturn(expectedDto);

        DeliveryOrderDto actualDto = orderService.create(inputDto);

        assertNotNull(actualDto);
        assertEquals(100L, actualDto.getId());
        assertEquals(OrderStatus.PENDING, actualDto.getStatus());

        ArgumentCaptor<OrderCreatedEvent> eventCaptor = ArgumentCaptor.forClass(OrderCreatedEvent.class);
        verify(eventPublisher).publishEvent(eventCaptor.capture());
        assertEquals(100L, eventCaptor.getValue().getOrderId());

        verifyNoInteractions(assetPricingPort, assetStockPort, storageAccountStatusPort);
        verify(asyncLogisticsService).generateSignedReceiptArchive(expectedDto);
    }

    @Test
    @DisplayName("confirm: переводить PENDING замовлення у IN_PROGRESS при активному сховищі та достатньому залишку")
    void confirm_activeStorageAndSufficientStock_setsInProgress() {
        DeliveryOrder existing = new DeliveryOrder();
        existing.setId(55L);
        existing.setStatus(OrderStatus.PENDING);
        existing.setVirtualAssetId(2L);
        existing.setQuantity(5L);

        DeliveryOrderDto expectedDto = new DeliveryOrderDto();
        expectedDto.setId(55L);
        expectedDto.setStatus(OrderStatus.IN_PROGRESS);

        when(orderRepository.findById(55L)).thenReturn(Optional.of(existing));
        when(assetPricingPort.getAssetPricing(2L))
                .thenReturn(new AssetPricingPort.AssetPricingInfo(2L, "ROBLOX", 10.0, 7L));
        when(storageAccountStatusPort.getStorageAccountStatus(7L))
                .thenReturn(new StorageAccountStatusPort.StorageAccountStatusInfo(7L, "bot_1", AccountStatus.ACTIVE));
        when(assetStockPort.getAssetStock(2L))
                .thenReturn(new AssetStockPort.AssetStockInfo(2L, "Dominus", 20L));
        when(orderRepository.save(existing)).thenReturn(existing);
        when(mapper.toDto(existing)).thenReturn(expectedDto);

        DeliveryOrderDto result = orderService.confirm(55L);

        assertEquals(OrderStatus.IN_PROGRESS, result.getStatus());
        verify(orderRepository).save(existing);
    }

    @Test
    @DisplayName("confirm: відхиляє підтвердження, якщо залишку активу недостатньо")
    void confirm_insufficientStock_throwsIllegalArgumentException() {
        DeliveryOrder existing = new DeliveryOrder();
        existing.setId(56L);
        existing.setStatus(OrderStatus.PENDING);
        existing.setVirtualAssetId(2L);
        existing.setQuantity(50L);

        when(orderRepository.findById(56L)).thenReturn(Optional.of(existing));
        when(assetPricingPort.getAssetPricing(2L))
                .thenReturn(new AssetPricingPort.AssetPricingInfo(2L, "ROBLOX", 10.0, 7L));
        when(storageAccountStatusPort.getStorageAccountStatus(7L))
                .thenReturn(new StorageAccountStatusPort.StorageAccountStatusInfo(7L, "bot_1", AccountStatus.ACTIVE));
        when(assetStockPort.getAssetStock(2L))
                .thenReturn(new AssetStockPort.AssetStockInfo(2L, "Dominus", 10L));

        assertThrows(IllegalArgumentException.class, () -> orderService.confirm(56L));
        verify(orderRepository, never()).save(any());
    }

    @Test
    @DisplayName("cancel: змінює статус на CANCELLED та публікує OrderCancelledEvent")
    void cancel_pendingOrder_cancelsAndPublishesEvent() {
        DeliveryOrder existing = new DeliveryOrder();
        existing.setId(10L);
        existing.setStatus(OrderStatus.PENDING);
        existing.setVirtualAssetId(1L);
        existing.setQuantity(2L);

        DeliveryOrderDto expectedDto = new DeliveryOrderDto();
        expectedDto.setId(10L);
        expectedDto.setStatus(OrderStatus.CANCELLED);

        when(orderRepository.findById(10L)).thenReturn(Optional.of(existing));
        when(orderRepository.save(existing)).thenReturn(existing);
        when(mapper.toDto(existing)).thenReturn(expectedDto);

        DeliveryOrderDto result = orderService.cancel(10L);

        assertEquals(OrderStatus.CANCELLED, result.getStatus());
        verify(eventPublisher).publishEvent(any(OrderCancelledEvent.class));
    }

    @Test
    @DisplayName("getAll: повертає список DTO замовлень")
    void getAll_ordersExist_returnsMappedDtoList() {
        DeliveryOrder order = new DeliveryOrder();
        order.setId(1L);
        DeliveryOrderDto dto = new DeliveryOrderDto();
        dto.setId(1L);

        when(orderRepository.findAll()).thenReturn(List.of(order));
        when(mapper.toDto(order)).thenReturn(dto);

        List<DeliveryOrderDto> result = orderService.getAll();

        assertEquals(1, result.size());
        assertEquals(1L, result.get(0).getId());
    }

    @Test
    @DisplayName("update: оновлює поля та синхронізує платформу й ціну через AssetPricingPort")
    void update_validData_updatesAndSavesOrder() {
        Long orderId = 1L;
        DeliveryOrder existing = new DeliveryOrder();
        existing.setId(orderId);
        existing.setCustomerTag("OldTag");
        existing.setPlatform("ROBLOX");

        DeliveryOrderDto updateDto = new DeliveryOrderDto();
        updateDto.setCustomerTag("NewTag");
        updateDto.setQuantity(5L);
        updateDto.setStatus(OrderStatus.COMPLETED);
        updateDto.setVirtualAssetId(2L);

        when(orderRepository.findById(orderId)).thenReturn(Optional.of(existing));
        when(assetPricingPort.getAssetPricing(2L))
                .thenReturn(new AssetPricingPort.AssetPricingInfo(2L, "STEAM", 10.0, 3L));
        when(orderRepository.save(existing)).thenReturn(existing);
        when(mapper.toDto(existing)).thenReturn(updateDto);

        DeliveryOrderDto result = orderService.update(orderId, updateDto);

        assertEquals("NewTag", result.getCustomerTag());
        assertEquals("STEAM", existing.getPlatform());
        assertEquals(50.0, existing.getTotalPrice());
        assertEquals(2L, existing.getVirtualAssetId());
    }

    @Test
    @DisplayName("delete: видаляє існуюче замовлення")
    void delete_validId_callsRepositoryDelete() {
        when(orderRepository.existsById(1L)).thenReturn(true);

        orderService.delete(1L);

        verify(orderRepository).deleteById(1L);
    }
}