package com.example.order.port;

import com.example.common.enums.AccountStatus;

public interface StorageAccountStatusPort {
    StorageAccountStatusInfo getStorageAccountStatus(Long storageAccountId);

    record StorageAccountStatusInfo(Long storageAccountId, String username, AccountStatus status) {
    }
}