package com.example.order.service;

import com.example.common.dto.DeliveryOrderDto;
import com.example.common.dto.VirtualAssetDto;
import com.example.common.enums.OrderStatus;
import com.example.order.client.CatalogClient;
import com.example.order.entity.DeliveryOrder;
import com.example.order.mapper.DeliveryOrderMapper;
import com.example.order.repository.DeliveryOrderRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DeliveryOrderServiceTest {

    @Mock
    private DeliveryOrderRepository orderRepository;

    @Mock
    private CatalogClient catalogClient;

    @Mock
    private DeliveryOrderMapper mapper;

    @Mock
    private OrderLogisticsAsyncService asyncLogisticsService;

    @InjectMocks
    private DeliveryOrderService orderService;

    @Test
    @DisplayName("create: резервує актив через CatalogClient, створює замовлення та запускає генерацію квитанції")
    void create_validRequest_reservesStockAndCreatesOrder() {
        DeliveryOrderDto inputDto = new DeliveryOrderDto();
        inputDto.setVirtualAssetId(1L);
        inputDto.setQuantity(3L);
        inputDto.setCustomerTag("Player1");

        VirtualAssetDto reservedAsset = new VirtualAssetDto();
        reservedAsset.setId(1L);
        reservedAsset.setAmount(7L);
        reservedAsset.setPlatform("ROBLOX");
        reservedAsset.setUnitPrice(5.0);

        DeliveryOrder entity = new DeliveryOrder();
        entity.setCustomerTag("Player1");
        entity.setQuantity(3L);

        DeliveryOrder savedEntity = new DeliveryOrder();
        savedEntity.setId(100L);
        savedEntity.setStatus(OrderStatus.PENDING);
        savedEntity.setPlatform("ROBLOX");
        savedEntity.setTotalPrice(15.0);
        savedEntity.setVirtualAssetId(1L);

        DeliveryOrderDto expectedDto = new DeliveryOrderDto();
        expectedDto.setId(100L);
        expectedDto.setStatus(OrderStatus.PENDING);
        expectedDto.setPlatform("ROBLOX");
        expectedDto.setTotalPrice(15.0);
        expectedDto.setVirtualAssetId(1L);

        when(catalogClient.reserveStock(1L, 3L)).thenReturn(reservedAsset);
        when(mapper.toEntity(inputDto)).thenReturn(entity);
        when(orderRepository.save(entity)).thenReturn(savedEntity);
        when(mapper.toDto(savedEntity)).thenReturn(expectedDto);

        DeliveryOrderDto actualDto = orderService.create(inputDto);

        assertNotNull(actualDto);
        assertEquals(100L, actualDto.getId());
        assertEquals(OrderStatus.PENDING, actualDto.getStatus());
        assertEquals("ROBLOX", actualDto.getPlatform());
        assertEquals(15.0, actualDto.getTotalPrice());

        ArgumentCaptor<DeliveryOrder> orderCaptor = ArgumentCaptor.forClass(DeliveryOrder.class);
        verify(orderRepository).save(orderCaptor.capture());
        assertEquals(1L, orderCaptor.getValue().getVirtualAssetId());
        verify(asyncLogisticsService).generateSignedReceiptArchive(expectedDto);
    }

    @Test
    @DisplayName("create: викидає виняток, якщо актив не знайдено")
    void create_assetNotFound_throwsRuntimeException() {
        DeliveryOrderDto inputDto = new DeliveryOrderDto();
        inputDto.setVirtualAssetId(999L);
        inputDto.setQuantity(1L);
        when(catalogClient.reserveStock(999L, 1L)).thenReturn(null);

        RuntimeException exception = assertThrows(
                RuntimeException.class,
                () -> orderService.create(inputDto)
        );
        assertTrue(exception.getMessage().contains("Virtual asset not found with id: 999"));
        verify(orderRepository, never()).save(any());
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
    @DisplayName("update: оновлює поля та синхронізує платформу з CatalogClient")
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

        VirtualAssetDto newAsset = new VirtualAssetDto();
        newAsset.setId(2L);
        newAsset.setPlatform("STEAM");
        newAsset.setUnitPrice(10.0);

        when(orderRepository.findById(orderId)).thenReturn(Optional.of(existing));
        when(catalogClient.getAssetById(2L)).thenReturn(newAsset);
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