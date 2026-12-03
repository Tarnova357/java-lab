package com.example.order.service;

import com.example.common.dto.DeliveryOrderDto;
import com.example.common.dto.OrderSettlementDto;
import com.example.common.enums.AccountStatus;
import com.example.common.enums.OrderStatus;
import com.example.common.event.OrderCancelledEvent;
import com.example.common.event.OrderCreatedEvent;
import com.example.order.annotation.MaskCustomerTag;
import com.example.order.entity.DeliveryOrder;
import com.example.order.mapper.DeliveryOrderMapper;
import com.example.order.port.AssetPricingPort;
import com.example.order.port.AssetStockPort;
import com.example.order.port.StorageAccountStatusPort;
import com.example.order.repository.DeliveryOrderRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class DeliveryOrderService {

    private static final double FALLBACK_USD_RATE = 41.50;

    private final DeliveryOrderRepository orderRepository;
    private final AssetPricingPort assetPricingPort;
    private final AssetStockPort assetStockPort;
    private final StorageAccountStatusPort storageAccountStatusPort;
    private final DeliveryOrderMapper mapper;
    private final OrderLogisticsAsyncService asyncLogisticsService;
    private final ApplicationEventPublisher eventPublisher;

    @Transactional
    public DeliveryOrderDto create(DeliveryOrderDto dto) {
        if (dto.getQuantity() == null || dto.getQuantity() <= 0) {
            throw new IllegalArgumentException("Quantity must be greater than 0");
        }

        DeliveryOrder entity = mapper.toEntity(dto);
        entity.setVirtualAssetId(dto.getVirtualAssetId());
        entity.setPlatform(dto.getPlatform() != null && !dto.getPlatform().isBlank() ? dto.getPlatform() : "UNKNOWN");
        entity.setTotalPrice(dto.getTotalPrice() != null ? dto.getTotalPrice() : 0.0);
        entity.setStatus(OrderStatus.PENDING);

        DeliveryOrder saved = orderRepository.save(entity);
        DeliveryOrderDto savedDto = mapper.toDto(saved);

        eventPublisher.publishEvent(new OrderCreatedEvent(
                UUID.randomUUID(),
                saved.getId(),
                saved.getVirtualAssetId(),
                saved.getQuantity()
        ));

        asyncLogisticsService.generateSignedReceiptArchive(savedDto);
        return savedDto;
    }

    @Transactional
    public DeliveryOrderDto confirm(Long id) {
        DeliveryOrder existing = orderRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Order not found with id: " + id));

        if (existing.getStatus() != OrderStatus.PENDING) {
            throw new IllegalArgumentException("Only PENDING orders can be confirmed");
        }

        AssetPricingPort.AssetPricingInfo pricing = assetPricingPort.getAssetPricing(existing.getVirtualAssetId());
        StorageAccountStatusPort.StorageAccountStatusInfo account =
                storageAccountStatusPort.getStorageAccountStatus(pricing.storageAccountId());

        if (account.status() != AccountStatus.ACTIVE) {
            throw new IllegalArgumentException(
                    "Cannot confirm order: storage account '" + account.username() + "' is " + account.status()
            );
        }

        AssetStockPort.AssetStockInfo stock = assetStockPort.getAssetStock(existing.getVirtualAssetId());
        if (stock.availableAmount() < existing.getQuantity()) {
            throw new IllegalArgumentException(
                    "Insufficient stock for asset '" + stock.name() + "': available " +
                            stock.availableAmount() + ", requested " + existing.getQuantity()
            );
        }

        existing.setStatus(OrderStatus.IN_PROGRESS);
        return mapper.toDto(orderRepository.save(existing));
    }

    @Transactional
    public DeliveryOrderDto cancel(Long id) {
        DeliveryOrder existing = orderRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Order not found with id: " + id));

        if (existing.getStatus() == OrderStatus.CANCELLED) {
            throw new IllegalArgumentException("Order is already cancelled");
        }

        existing.setStatus(OrderStatus.CANCELLED);
        DeliveryOrder saved = orderRepository.save(existing);

        eventPublisher.publishEvent(new OrderCancelledEvent(
                UUID.randomUUID(),
                saved.getId(),
                saved.getVirtualAssetId(),
                saved.getQuantity()
        ));

        return mapper.toDto(saved);
    }

    public OrderSettlementDto calculateOrderSettlement(Long orderId, long timeoutMs) {
        DeliveryOrderDto order = getById(orderId);
        return calculateOrderSettlementWithUrls(
                order,
                asyncLogisticsService.getDefaultNbuUrl(),
                asyncLogisticsService.getDefaultKeycloakDiscoveryUrl(),
                timeoutMs
        );
    }

    public OrderSettlementDto calculateOrderSettlementWithUrls(
            DeliveryOrderDto order,
            String nbuUrl,
            String keycloakDiscoveryUrl,
            long timeoutMs) {

        long startTime = System.currentTimeMillis();

        CompletableFuture<Double> rateFuture = asyncLogisticsService
                .fetchLiveUsdRateFromNbu(nbuUrl, timeoutMs)
                .orTimeout(timeoutMs, TimeUnit.MILLISECONDS)
                .exceptionally(ex -> FALLBACK_USD_RATE);

        CompletableFuture<String> oidcFuture = asyncLogisticsService
                .verifyKeycloakOidcHealth(keycloakDiscoveryUrl, timeoutMs)
                .orTimeout(timeoutMs, TimeUnit.MILLISECONDS)
                .handle((res, ex) -> ex != null
                        ? "FALLBACK_UNVERIFIED (" + ex.getMessage() + ")"
                        : res);

        return rateFuture.thenCombine(oidcFuture, (rate, oidcStatus) -> {
            long elapsed = System.currentTimeMillis() - startTime;
            double amountUsd = order.getTotalPrice() != null ? order.getTotalPrice() : 0.0;
            double amountUah = Math.round(amountUsd * rate * 100.0) / 100.0;
            boolean verified = oidcStatus.startsWith("ACTIVE");

            return new OrderSettlementDto(
                    order.getId(),
                    amountUsd,
                    rate,
                    amountUah,
                    oidcStatus,
                    verified,
                    elapsed
            );
        }).join();
    }

    @MaskCustomerTag()
    public List<DeliveryOrderDto> getAll() {
        return orderRepository.findAll().stream()
                .map(mapper::toDto)
                .collect(Collectors.toList());
    }

    public List<DeliveryOrderDto> getAllViaSelfInvocation() {
        return this.getAll();
    }

    @MaskCustomerTag()
    public DeliveryOrderDto getById(Long id) {
        DeliveryOrder entity = orderRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Order not found with id: " + id));
        return mapper.toDto(entity);
    }

    @Transactional
    public DeliveryOrderDto update(Long id, DeliveryOrderDto dto) {
        DeliveryOrder existing = orderRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Order not found with id: " + id));

        AssetPricingPort.AssetPricingInfo pricing = assetPricingPort.getAssetPricing(dto.getVirtualAssetId());

        existing.setCustomerTag(dto.getCustomerTag());
        existing.setQuantity(dto.getQuantity());
        existing.setPlatform(pricing.platform());
        existing.setTotalPrice(pricing.unitPrice() * dto.getQuantity());
        existing.setStatus(dto.getStatus() != null ? dto.getStatus() : existing.getStatus());
        existing.setVirtualAssetId(pricing.assetId());

        return mapper.toDto(orderRepository.save(existing));
    }

    @Transactional
    public void delete(Long id) {
        if (!orderRepository.existsById(id)) {
            throw new RuntimeException("Order not found with id: " + id);
        }
        orderRepository.deleteById(id);
    }
}