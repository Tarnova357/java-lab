package com.example.order.controller;

import com.example.order.entity.CustomRevisionEntity;
import com.example.order.entity.DeliveryOrder;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.hibernate.envers.AuditReader;
import org.hibernate.envers.AuditReaderFactory;
import org.hibernate.envers.RevisionType;
import org.hibernate.envers.query.AuditEntity;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/admin/audit")
@RequiredArgsConstructor
public class OrderAuditHistoryController {

    private final EntityManager entityManager;

    public record OrderRevisionDto(
            int revisionNumber,
            String revisionType,
            Instant revisionTimestamp,
            String author,
            Map<String, Object> entityState
    ) {
    }

    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/orders/{id}")
    @Transactional(readOnly = true)
    @SuppressWarnings("unchecked")
    public ResponseEntity<List<OrderRevisionDto>> getOrderHistory(@PathVariable Long id) {
        AuditReader reader = AuditReaderFactory.get(entityManager);
        List<Object[]> revisions = reader.createQuery()
                .forRevisionsOfEntity(DeliveryOrder.class, false, true)
                .add(AuditEntity.id().eq(id))
                .getResultList();

        List<OrderRevisionDto> result = revisions.stream().map(row -> {
            DeliveryOrder entity = (DeliveryOrder) row[0];
            CustomRevisionEntity rev = (CustomRevisionEntity) row[1];
            RevisionType revType = (RevisionType) row[2];

            Map<String, Object> state = new LinkedHashMap<>();
            state.put("id", entity.getId());
            state.put("customerTag", entity.getCustomerTag());
            state.put("quantity", entity.getQuantity());
            state.put("totalPrice", entity.getTotalPrice());
            state.put("platform", entity.getPlatform());
            state.put("status", entity.getStatus());
            state.put("virtualAssetId", entity.getVirtualAssetId());
            state.put("createdBy", entity.getCreatedBy());
            state.put("updatedBy", entity.getUpdatedBy());

            return new OrderRevisionDto(
                    rev.getRev(),
                    revType.name(),
                    Instant.ofEpochMilli(rev.getRevtstmp()),
                    rev.getUsername(),
                    state
            );
        }).toList();

        return ResponseEntity.ok(result);
    }
}