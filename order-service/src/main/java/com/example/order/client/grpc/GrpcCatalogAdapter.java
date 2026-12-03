package com.example.order.client.grpc;

import com.example.common.enums.AccountStatus;
import com.example.common.grpc.AssetIdRequest;
import com.example.common.grpc.AssetPricingResponse;
import com.example.common.grpc.AssetStockResponse;
import com.example.common.grpc.CatalogQueryServiceGrpc;
import com.example.common.grpc.StorageAccountIdRequest;
import com.example.common.grpc.StorageAccountStatusResponse;
import com.example.order.exception.CatalogResourceNotFoundException;
import com.example.order.exception.CatalogServiceUnavailableException;
import com.example.order.port.CatalogPort;
import io.grpc.ManagedChannel;
import io.grpc.ManagedChannelBuilder;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.DisposableBean;

import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

@Slf4j
public class GrpcCatalogAdapter implements CatalogPort, DisposableBean {

    private final ManagedChannel channel;
    private final CatalogQueryServiceGrpc.CatalogQueryServiceBlockingStub blockingStub;
    private final long deadlineMs;

    public GrpcCatalogAdapter(String host, int port, long deadlineMs) {
        this.channel = ManagedChannelBuilder.forAddress(host, port)
                .usePlaintext()
                .build();
        this.blockingStub = CatalogQueryServiceGrpc.newBlockingStub(channel);
        this.deadlineMs = deadlineMs;
    }

    @Override
    public AssetPricingInfo getAssetPricing(Long assetId) {
        AssetPricingResponse response = executeWithExceptionTranslation(
                "Asset ID=" + assetId,
                () -> stubWithDeadline().getAssetPricing(
                        AssetIdRequest.newBuilder().setAssetId(assetId).build()
                )
        );
        return new AssetPricingInfo(
                response.getAssetId(),
                response.getPlatform(),
                response.getUnitPrice(),
                response.getStorageAccountId()
        );
    }

    @Override
    public AssetStockInfo getAssetStock(Long assetId) {
        AssetStockResponse response = executeWithExceptionTranslation(
                "Asset ID=" + assetId,
                () -> stubWithDeadline().getAssetStock(
                        AssetIdRequest.newBuilder().setAssetId(assetId).build()
                )
        );
        return new AssetStockInfo(
                response.getAssetId(),
                response.getName(),
                response.getAvailableAmount()
        );
    }

    @Override
    public StorageAccountStatusInfo getStorageAccountStatus(Long storageAccountId) {
        StorageAccountStatusResponse response = executeWithExceptionTranslation(
                "StorageAccount ID=" + storageAccountId,
                () -> stubWithDeadline().getStorageAccountStatus(
                        StorageAccountIdRequest.newBuilder().setStorageAccountId(storageAccountId).build()
                )
        );
        return new StorageAccountStatusInfo(
                response.getStorageAccountId(),
                response.getUsername(),
                AccountStatus.valueOf(response.getStatus())
        );
    }

    private CatalogQueryServiceGrpc.CatalogQueryServiceBlockingStub stubWithDeadline() {
        return blockingStub.withDeadlineAfter(deadlineMs, TimeUnit.MILLISECONDS);
    }

    private <T> T executeWithExceptionTranslation(String resourceLabel, Supplier<T> action) {
        try {
            return action.get();
        } catch (StatusRuntimeException ex) {
            if (ex.getStatus().getCode() == Status.Code.NOT_FOUND) {
                log.warn("[gRPC Adapter] Ресурс не знайдено: {}", resourceLabel);
                throw new CatalogResourceNotFoundException(resourceLabel + " not found in catalog-service");
            }
            log.error("[gRPC Adapter] Помилка gRPC для {} (status={}): {}",
                    resourceLabel, ex.getStatus().getCode(), ex.getMessage());
            throw new CatalogServiceUnavailableException(
                    "Catalog service unavailable via gRPC (" + ex.getStatus().getCode() + "): " + ex.getMessage(), ex
            );
        }
    }

    @Override
    public void destroy() throws Exception {
        if (channel != null && !channel.isShutdown()) {
            channel.shutdown().awaitTermination(5, TimeUnit.SECONDS);
        }
    }
}