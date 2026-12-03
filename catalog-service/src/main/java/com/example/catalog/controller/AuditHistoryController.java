package com.example.catalog.controller;

import com.example.catalog.dto.EntityRevisionDto;
import com.example.catalog.entity.CustomRevisionEntity;
import com.example.catalog.entity.StorageAccount;
import com.example.catalog.entity.VirtualAsset;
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
public class AuditHistoryController {

    private final EntityManager entityManager;

    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/virtual-assets/{id}")
    @Transactional(readOnly = true)
    @SuppressWarnings("unchecked")
    public ResponseEntity<List<EntityRevisionDto>> getVirtualAssetHistory(@PathVariable Long id) {
        AuditReader reader = AuditReaderFactory.get(entityManager);
        List<Object[]> revisions = reader.createQuery()
                .forRevisionsOfEntity(VirtualAsset.class, false, true)
                .add(AuditEntity.id().eq(id))
                .getResultList();

        List<EntityRevisionDto> result = revisions.stream().map(row -> {
            VirtualAsset entity = (VirtualAsset) row[0];
            CustomRevisionEntity rev = (CustomRevisionEntity) row[1];
            RevisionType revType = (RevisionType) row[2];

            Map<String, Object> state = new LinkedHashMap<>();
            state.put("id", entity.getId());
            state.put("name", entity.getName());
            state.put("amount", entity.getAmount());
            state.put("platform", entity.getPlatform());
            state.put("unitPrice", entity.getUnitPrice());
            state.put("storageAccountId", entity.getStorageAccount() != null ? entity.getStorageAccount().getId() : null);
            state.put("createdBy", entity.getCreatedBy());
            state.put("updatedBy", entity.getUpdatedBy());

            return new EntityRevisionDto(
                    rev.getRev(),
                    revType.name(),
                    Instant.ofEpochMilli(rev.getRevtstmp()),
                    rev.getUsername(),
                    state
            );
        }).toList();

        return ResponseEntity.ok(result);
    }

    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/storage-accounts/{id}")
    @Transactional(readOnly = true)
    @SuppressWarnings("unchecked")
    public ResponseEntity<List<EntityRevisionDto>> getStorageAccountHistory(@PathVariable Long id) {
        AuditReader reader = AuditReaderFactory.get(entityManager);
        List<Object[]> revisions = reader.createQuery()
                .forRevisionsOfEntity(StorageAccount.class, false, true)
                .add(AuditEntity.id().eq(id))
                .getResultList();

        List<EntityRevisionDto> result = revisions.stream().map(row -> {
            StorageAccount entity = (StorageAccount) row[0];
            CustomRevisionEntity rev = (CustomRevisionEntity) row[1];
            RevisionType revType = (RevisionType) row[2];

            Map<String, Object> state = new LinkedHashMap<>();
            state.put("id", entity.getId());
            state.put("username", entity.getUsername());
            state.put("platform", entity.getPlatform());
            state.put("status", entity.getStatus());
            state.put("createdBy", entity.getCreatedBy());
            state.put("updatedBy", entity.getUpdatedBy());

            return new EntityRevisionDto(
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