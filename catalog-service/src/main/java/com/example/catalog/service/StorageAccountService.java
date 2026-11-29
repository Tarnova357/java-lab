package com.example.catalog.service;

import com.example.catalog.entity.StorageAccount;
import com.example.catalog.entity.VirtualAsset;
import com.example.catalog.mapper.StorageAccountMapper;
import com.example.catalog.repository.StorageAccountRepository;
import com.example.catalog.repository.VirtualAssetRepository;
import com.example.common.dto.StorageAccountDto;
import com.example.common.enums.AccountStatus;
import com.example.common.event.StorageAccountStatusChangedEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class StorageAccountService {

    private final StorageAccountRepository repository;
    private final VirtualAssetRepository virtualAssetRepository;
    private final StorageAccountMapper mapper;
    private final ApplicationEventPublisher eventPublisher;

    @Transactional
    public StorageAccountDto create(StorageAccountDto dto) {
        StorageAccount entity = mapper.toEntity(dto);
        if (entity.getStatus() == null) {
            entity.setStatus(AccountStatus.ACTIVE);
        }
        return mapper.toDto(repository.save(entity));
    }

    public List<StorageAccountDto> getAll() {
        return repository.findAll().stream()
                .map(mapper::toDto)
                .collect(Collectors.toList());
    }

    public StorageAccountDto getById(Long id) {
        StorageAccount entity = repository.findById(id)
                .orElseThrow(() -> new RuntimeException("Account not found with id: " + id));
        return mapper.toDto(entity);
    }

    @Transactional
    public StorageAccountDto update(Long id, StorageAccountDto dto) {
        StorageAccount existing = repository.findById(id)
                .orElseThrow(() -> new RuntimeException("Account not found with id: " + id));

        if (!existing.getPlatform().equalsIgnoreCase(dto.getPlatform())) {
            if (virtualAssetRepository.existsByStorageAccountId(id)) {
                throw new IllegalArgumentException("Cannot change platform to " + dto.getPlatform() +
                        ": storage account has linked assets. Remove or transfer them first.");
            }
        }

        AccountStatus oldStatus = existing.getStatus();
        existing.setUsername(dto.getUsername());
        existing.setPlatform(dto.getPlatform().toUpperCase());
        existing.setStatus(dto.getStatus());

        StorageAccount saved = repository.save(existing);

        if (oldStatus != saved.getStatus()) {
            List<Long> affectedAssetIds = virtualAssetRepository.findByStorageAccountId(saved.getId())
                    .stream()
                    .map(VirtualAsset::getId)
                    .toList();

            eventPublisher.publishEvent(new StorageAccountStatusChangedEvent(
                    UUID.randomUUID(),
                    saved.getId(),
                    saved.getStatus(),
                    affectedAssetIds
            ));
        }

        return mapper.toDto(saved);
    }

    @Transactional
    public void delete(Long id) {
        if (!repository.existsById(id)) {
            throw new RuntimeException("Account not found with id: " + id);
        }
        repository.deleteById(id);
    }
}