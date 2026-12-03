package com.example.catalog.grpc;

import com.example.catalog.service.StorageAccountService;
import com.example.catalog.service.VirtualAssetService;
import com.example.common.dto.StorageAccountDto;
import com.example.common.dto.VirtualAssetDto;
import com.example.common.grpc.AssetIdRequest;
import com.example.common.grpc.AssetPricingResponse;
import com.example.common.grpc.AssetStockResponse;
import com.example.common.grpc.CatalogQueryServiceGrpc;
import com.example.common.grpc.StorageAccountIdRequest;
import com.example.common.grpc.StorageAccountStatusResponse;
import io.grpc.Status;
import io.grpc.stub.StreamObserver;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class CatalogGrpcServiceImpl extends CatalogQueryServiceGrpc.CatalogQueryServiceImplBase {

    private final VirtualAssetService virtualAssetService;
    private final StorageAccountService storageAccountService;

    @Override
    public void getAssetPricing(AssetIdRequest request, StreamObserver<AssetPricingResponse> responseObserver) {
        try {
            VirtualAssetDto asset = virtualAssetService.getById(request.getAssetId());
            AssetPricingResponse response = AssetPricingResponse.newBuilder()
                    .setAssetId(asset.getId())
                    .setPlatform(asset.getPlatform())
                    .setUnitPrice(asset.getUnitPrice())
                    .setStorageAccountId(asset.getStorageAccountId())
                    .build();
            responseObserver.onNext(response);
            responseObserver.onCompleted();
        } catch (RuntimeException ex) {
            log.warn("[gRPC Server] Актив ID={} не знайдено: {}", request.getAssetId(), ex.getMessage());
            responseObserver.onError(Status.NOT_FOUND
                    .withDescription(ex.getMessage())
                    .asRuntimeException());
        }
    }

    @Override
    public void getAssetStock(AssetIdRequest request, StreamObserver<AssetStockResponse> responseObserver) {
        try {
            VirtualAssetDto asset = virtualAssetService.getById(request.getAssetId());
            AssetStockResponse response = AssetStockResponse.newBuilder()
                    .setAssetId(asset.getId())
                    .setName(asset.getName())
                    .setAvailableAmount(asset.getAmount())
                    .build();
            responseObserver.onNext(response);
            responseObserver.onCompleted();
        } catch (RuntimeException ex) {
            log.warn("[gRPC Server] Актив ID={} не знайдено: {}", request.getAssetId(), ex.getMessage());
            responseObserver.onError(Status.NOT_FOUND
                    .withDescription(ex.getMessage())
                    .asRuntimeException());
        }
    }

    @Override
    public void getStorageAccountStatus(StorageAccountIdRequest request,
                                        StreamObserver<StorageAccountStatusResponse> responseObserver) {
        try {
            StorageAccountDto account = storageAccountService.getById(request.getStorageAccountId());
            StorageAccountStatusResponse response = StorageAccountStatusResponse.newBuilder()
                    .setStorageAccountId(account.getId())
                    .setUsername(account.getUsername())
                    .setStatus(account.getStatus().name())
                    .build();
            responseObserver.onNext(response);
            responseObserver.onCompleted();
        } catch (RuntimeException ex) {
            log.warn("[gRPC Server] Сховище ID={} не знайдено: {}", request.getStorageAccountId(), ex.getMessage());
            responseObserver.onError(Status.NOT_FOUND
                    .withDescription(ex.getMessage())
                    .asRuntimeException());
        }
    }
}