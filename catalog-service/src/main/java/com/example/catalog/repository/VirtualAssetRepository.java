package com.example.catalog.repository;

import com.example.catalog.entity.VirtualAsset;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface VirtualAssetRepository extends JpaRepository<VirtualAsset, Long> {
    List<VirtualAsset> findByStorageAccountId(Long storageAccountId);
    boolean existsByStorageAccountId(Long storageAccountId);
    Optional<VirtualAsset> findByNameAndStorageAccountId(String name, Long storageAccountId);
}