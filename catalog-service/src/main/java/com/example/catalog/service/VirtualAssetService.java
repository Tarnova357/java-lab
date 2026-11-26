package com.example.catalog.service;

import com.example.catalog.entity.StorageAccount;
import com.example.catalog.entity.VirtualAsset;
import com.example.catalog.mapper.VirtualAssetMapper;
import com.example.catalog.repository.StorageAccountRepository;
import com.example.catalog.repository.VirtualAssetRepository;
import com.example.common.dto.VirtualAssetDto;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class VirtualAssetService {

    private final VirtualAssetRepository assetRepository;
    private final StorageAccountRepository accountRepository;
    private final VirtualAssetMapper mapper;

    @Transactional
    public VirtualAssetDto create(VirtualAssetDto dto) {
        StorageAccount account = accountRepository.findById(dto.getStorageAccountId())
                .orElseThrow(() -> new RuntimeException("Storage account not found: " + dto.getStorageAccountId()));

        if (!account.getPlatform().equalsIgnoreCase(dto.getPlatform())) {
            throw new IllegalArgumentException("Virtual asset platform must match the storage account platform");
        }

        VirtualAsset entity = mapper.toEntity(dto);
        entity.setStorageAccount(account);
        return mapper.toDto(assetRepository.save(entity));
    }

    public List<VirtualAssetDto> getAll() {
        return assetRepository.findAll().stream()
                .map(mapper::toDto)
                .collect(Collectors.toList());
    }

    public VirtualAssetDto getById(Long id) {
        VirtualAsset entity = assetRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Asset not found with id: " + id));
        return mapper.toDto(entity);
    }

    @Transactional
    public VirtualAssetDto update(Long id, VirtualAssetDto dto) {
        VirtualAsset existing = assetRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Asset not found with id: " + id));

        StorageAccount account = accountRepository.findById(dto.getStorageAccountId())
                .orElseThrow(() -> new RuntimeException("Storage account not found: " + dto.getStorageAccountId()));

        if (!account.getPlatform().equalsIgnoreCase(dto.getPlatform())) {
            throw new IllegalArgumentException("Virtual asset platform must match the storage account platform");
        }

        existing.setName(dto.getName());
        existing.setAssetType(dto.getAssetType());
        existing.setAmount(dto.getAmount());
        existing.setPlatform(dto.getPlatform().toUpperCase());
        existing.setUnitPrice(dto.getUnitPrice());
        existing.setStorageAccount(account);

        return mapper.toDto(assetRepository.save(existing));
    }

    @Transactional
    public VirtualAssetDto reserveStock(Long assetId, Long quantity) {
        VirtualAsset asset = assetRepository.findById(assetId)
                .orElseThrow(() -> new RuntimeException("Virtual asset not found with id: " + assetId));

        if (asset.getAmount() < quantity) {
            throw new IllegalArgumentException(
                    "Insufficient assets in storage. Available: " + asset.getAmount() + ", requested: " + quantity);
        }

        asset.setAmount(asset.getAmount() - quantity);
        return mapper.toDto(assetRepository.save(asset));
    }

    @Transactional
    public VirtualAssetDto releaseStock(Long assetId, Long quantity) {
        VirtualAsset asset = assetRepository.findById(assetId)
                .orElseThrow(() -> new RuntimeException("Virtual asset not found with id: " + assetId));

        asset.setAmount(asset.getAmount() + quantity);
        return mapper.toDto(assetRepository.save(asset));
    }

    @Transactional
    public void delete(Long id) {
        if (!assetRepository.existsById(id)) {
            throw new RuntimeException("Asset not found with id: " + id);
        }
        assetRepository.deleteById(id);
    }
}