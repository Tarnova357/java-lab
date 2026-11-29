package com.example.common.event;

import com.example.common.enums.AccountStatus;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.UUID;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class StorageAccountStatusChangedEvent {
    private UUID eventId;
    private Long storageAccountId;
    private AccountStatus newStatus;
    private List<Long> affectedAssetIds;
}