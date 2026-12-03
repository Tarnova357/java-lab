package com.example.catalog.grpc;

import com.example.catalog.service.StorageAccountService;
import com.example.catalog.service.VirtualAssetService;
import com.example.common.dto.StorageAccountDto;
import com.example.common.dto.VirtualAssetDto;
import com.example.common.enums.AccountStatus;
import com.example.common.grpc.AssetIdRequest;
import com.example.common.grpc.AssetPricingResponse;
import com.example.common.grpc.AssetStockResponse;
import com.example.common.grpc.StorageAccountIdRequest;
import com.example.common.grpc.StorageAccountStatusResponse;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import io.grpc.stub.StreamObserver;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CatalogGrpcServiceImplTest {

    @Mock
    private VirtualAssetService virtualAssetService;

    @Mock
    private StorageAccountService storageAccountService;

    @InjectMocks
    private CatalogGrpcServiceImpl grpcService;

    @Test
    @DisplayName("getAssetPricing: повертає ціну та платформу активу")
    @SuppressWarnings("unchecked")
    void getAssetPricing_existingAsset_returnsResponse() {
        VirtualAssetDto asset = new VirtualAssetDto();
        asset.setId(1L);
        asset.setPlatform("ROBLOX");
        asset.setUnitPrice(25.5);
        asset.setStorageAccountId(10L);

        when(virtualAssetService.getById(1L)).thenReturn(asset);
        StreamObserver<AssetPricingResponse> observer = mock(StreamObserver.class);

        grpcService.getAssetPricing(AssetIdRequest.newBuilder().setAssetId(1L).build(), observer);

        ArgumentCaptor<AssetPricingResponse> captor = ArgumentCaptor.forClass(AssetPricingResponse.class);
        verify(observer).onNext(captor.capture());
        verify(observer).onCompleted();

        assertEquals("ROBLOX", captor.getValue().getPlatform());
        assertEquals(25.5, captor.getValue().getUnitPrice());
        assertEquals(10L, captor.getValue().getStorageAccountId());
    }

    @Test
    @DisplayName("getAssetStock: повертає статус NOT_FOUND, якщо актив відсутній")
    @SuppressWarnings("unchecked")
    void getAssetStock_missingAsset_returnsNotFoundStatus() {
        when(virtualAssetService.getById(99L)).thenThrow(new RuntimeException("Asset not found"));
        StreamObserver<AssetStockResponse> observer = mock(StreamObserver.class);

        grpcService.getAssetStock(AssetIdRequest.newBuilder().setAssetId(99L).build(), observer);

        ArgumentCaptor<Throwable> errorCaptor = ArgumentCaptor.forClass(Throwable.class);
        verify(observer).onError(errorCaptor.capture());
        verify(observer, never()).onCompleted();

        StatusRuntimeException ex = assertInstanceOf(StatusRuntimeException.class, errorCaptor.getValue());
        assertEquals(Status.Code.NOT_FOUND, ex.getStatus().getCode());
    }

    @Test
    @DisplayName("getStorageAccountStatus: повертає статус сховища")
    @SuppressWarnings("unchecked")
    void getStorageAccountStatus_existingAccount_returnsResponse() {
        StorageAccountDto account = new StorageAccountDto();
        account.setId(5L);
        account.setUsername("vault_bot");
        account.setStatus(AccountStatus.ACTIVE);

        when(storageAccountService.getById(5L)).thenReturn(account);
        StreamObserver<StorageAccountStatusResponse> observer = mock(StreamObserver.class);

        grpcService.getStorageAccountStatus(
                StorageAccountIdRequest.newBuilder().setStorageAccountId(5L).build(),
                observer
        );

        ArgumentCaptor<StorageAccountStatusResponse> captor = ArgumentCaptor.forClass(StorageAccountStatusResponse.class);
        verify(observer).onNext(captor.capture());
        verify(observer).onCompleted();

        assertEquals("vault_bot", captor.getValue().getUsername());
        assertEquals("ACTIVE", captor.getValue().getStatus());
    }
}