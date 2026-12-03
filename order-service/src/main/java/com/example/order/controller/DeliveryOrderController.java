package com.example.order.controller;

import com.example.order.annotation.IdempotencyKey;
import com.example.order.annotation.IdempotentRequest;
import com.example.order.annotation.PostCreatedJsonMapping;
import com.example.common.dto.DeliveryOrderDto;
import com.example.order.service.DeliveryOrderService;
import com.example.order.service.OrderLogisticsAsyncService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@Slf4j
@RestController
@RequestMapping("/api/orders")
@RequiredArgsConstructor
public class DeliveryOrderController {

    private final DeliveryOrderService service;
    private final OrderLogisticsAsyncService asyncLogisticsService;

    @PreAuthorize("hasAnyRole('USER', 'ADMIN')")
    @PostCreatedJsonMapping
    @IdempotentRequest
    public DeliveryOrderDto create(@Valid @RequestBody DeliveryOrderDto dto,
                                   @IdempotencyKey String idempotencyKey) {
        log.info("Оформлення замовлення [Idempotency-Key: {}] для клієнта: {}", idempotencyKey, dto.getCustomerTag());
        return service.create(dto);
    }

    @PreAuthorize("hasAnyRole('USER', 'ADMIN')")
    @GetMapping
    public ResponseEntity<List<DeliveryOrderDto>> getAll() {
        return ResponseEntity.ok(service.getAll());
    }

    @PreAuthorize("hasAnyRole('USER', 'ADMIN')")
    @GetMapping("/self-invocation")
    public ResponseEntity<List<DeliveryOrderDto>> getAllSelfInvocation() {
        return ResponseEntity.ok(service.getAllViaSelfInvocation());
    }

    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/{id}")
    public ResponseEntity<DeliveryOrderDto> getById(@PathVariable Long id) {
        return ResponseEntity.ok(service.getById(id));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PutMapping("/{id}")
    public ResponseEntity<DeliveryOrderDto> update(@PathVariable Long id, @Valid @RequestBody DeliveryOrderDto dto) {
        return ResponseEntity.ok(service.update(id, dto));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        service.delete(id);
        return ResponseEntity.noContent().build();
    }
    @PreAuthorize("hasAnyRole('USER', 'ADMIN')")
    @GetMapping("/{id}/settlement")
    public ResponseEntity<com.example.common.dto.OrderSettlementDto> getOrderSettlement(
            @PathVariable Long id,
            @RequestParam(defaultValue = "3000") long timeoutMs) {
        return ResponseEntity.ok(service.calculateOrderSettlement(id, timeoutMs));
    }

    @PreAuthorize("hasAnyRole('USER', 'ADMIN')")
    @PostMapping("/stress-queue")
    public ResponseEntity<java.util.Map<String, String>> stressLimitedQueue(
            @RequestParam(defaultValue = "5") int requestsCount) {
        String url = asyncLogisticsService.getDefaultNbuUrl();
        for (int i = 0; i < requestsCount; i++) {
            asyncLogisticsService.executeNetworkCheckInLimitedPool(url);
        }
        return ResponseEntity.ok(java.util.Map.of("status", "Queued " + requestsCount + " tasks"));
    }
    @PreAuthorize("hasAnyRole('USER', 'ADMIN')")
    @PostMapping("/{id}/cancel")
    public ResponseEntity<DeliveryOrderDto> cancel(@PathVariable Long id) {
        return ResponseEntity.ok(service.cancel(id));
    }
    @PreAuthorize("hasAnyRole('USER', 'ADMIN')")
    @PostMapping("/{id}/confirm")
    public ResponseEntity<DeliveryOrderDto> confirm(@PathVariable Long id) {
        return ResponseEntity.ok(service.confirm(id));
    }
}