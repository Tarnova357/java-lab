package com.example.catalog.repository;

import com.example.catalog.entity.StorageAccount;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface StorageAccountRepository extends JpaRepository<StorageAccount, Long> {
}