package com.example.order.client;

import com.example.common.enums.AccountStatus;
import com.example.common.grpc.AssetIdRequest;
import com.example.common.grpc.AssetPricingResponse;
import com.example.common.grpc.AssetStockResponse;
import com.example.common.grpc.CatalogQueryServiceGrpc;
import com.example.common.grpc.StorageAccountIdRequest;
import com.example.common.grpc.StorageAccountStatusResponse;
import com.example.order.client.grpc.GrpcCatalogAdapter;
import com.example.order.client.http.HttpCatalogAdapter;
import com.example.order.config.CatalogClientConfig;
import com.example.order.exception.CatalogResourceNotFoundException;
import com.example.order.exception.CatalogServiceUnavailableException;
import com.example.order.exception.GlobalExceptionHandler;
import com.example.order.port.AssetPricingPort;
import com.example.order.port.AssetStockPort;
import com.example.order.port.CatalogPort;
import com.example.order.port.StorageAccountStatusPort;
import com.sun.net.httpserver.HttpServer;
import io.grpc.Server;
import io.grpc.ServerBuilder;
import io.grpc.Status;
import io.grpc.stub.StreamObserver;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class CatalogAdaptersTest {

    private final CatalogClientConfig clientConfig = new CatalogClientConfig();

    @Test
    @DisplayName("1. Невідоме значення catalog.client.transport зупиняє ініціалізацію біна")
    void config_invalidTransport_throwsIllegalStateException() {
        IllegalStateException ex = assertThrows(IllegalStateException.class, () ->
                clientConfig.catalogPortAdapter(
                        "soap",
                        "http://localhost:8080",
                        1000,
                        1000,
                        "localhost",
                        9090,
                        1000
                )
        );
        assertTrue(ex.getMessage().contains("Invalid catalog.client.transport"));
    }

    @Test
    @DisplayName("2. HTTP-адаптер (@HttpExchange): успішні запити, 404 -> NotFound та read-timeout/500 -> Unavailable")
    void httpAdapter_handlesSuccessNotFoundAndUnavailable() throws Exception {
        CountDownLatch slowRequestLatch = new CountDownLatch(1);
        HttpServer server = HttpServer.create(new InetSocketAddress(0), 0);
        server.setExecutor(Executors.newCachedThreadPool());

        server.createContext("/api/internal/assets/1", exchange -> {
            byte[] body = """
                    {"id":1,"name":"Dominus","assetType":"ITEM","amount":42,"platform":"ROBLOX","unitPrice":19.99,"storageAccountId":3}
                    """.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(body);
            }
        });
        server.createContext("/api/internal/storage-accounts/3", exchange -> {
            byte[] body = """
                    {"id":3,"username":"vault_main","platform":"ROBLOX","status":"ACTIVE"}
                    """.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(body);
            }
        });
        server.createContext("/api/internal/assets/404", exchange -> {
            exchange.sendResponseHeaders(404, -1);
            exchange.close();
        });
        server.createContext("/api/internal/assets/500", exchange -> {
            exchange.sendResponseHeaders(500, -1);
            exchange.close();
        });
        server.createContext("/api/internal/assets/999", exchange -> {
            try {
                slowRequestLatch.await(5, TimeUnit.SECONDS);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
            exchange.sendResponseHeaders(200, -1);
            exchange.close();
        });
        server.start();

        try {
            String baseUrl = "http://localhost:" + server.getAddress().getPort();
            CatalogPort port = clientConfig.catalogPortAdapter(
                    "http", baseUrl, 500, 200, "localhost", 9090, 1000
            );
            assertInstanceOf(HttpCatalogAdapter.class, port);

            AssetPricingPort.AssetPricingInfo pricing = port.getAssetPricing(1L);
            assertEquals("ROBLOX", pricing.platform());
            assertEquals(19.99, pricing.unitPrice());

            AssetStockPort.AssetStockInfo stock = port.getAssetStock(1L);
            assertEquals(42L, stock.availableAmount());

            StorageAccountStatusPort.StorageAccountStatusInfo account = port.getStorageAccountStatus(3L);
            assertEquals(AccountStatus.ACTIVE, account.status());

            assertThrows(CatalogResourceNotFoundException.class, () -> port.getAssetPricing(404L));
            assertThrows(CatalogServiceUnavailableException.class, () -> port.getAssetPricing(500L));
            assertThrows(CatalogServiceUnavailableException.class, () -> port.getAssetPricing(999L));
        } finally {
            slowRequestLatch.countDown();
            server.stop(0);
        }
    }

    @Test
    @DisplayName("3. gRPC-адаптер: успішні RPC-виклики, NOT_FOUND -> NotFound та перевищення deadline -> Unavailable")
    void grpcAdapter_handlesSuccessNotFoundAndDeadlineExceeded() throws Exception {
        CountDownLatch slowCallLatch = new CountDownLatch(1);

        CatalogQueryServiceGrpc.CatalogQueryServiceImplBase stubService =
                new CatalogQueryServiceGrpc.CatalogQueryServiceImplBase() {
                    @Override
                    public void getAssetPricing(AssetIdRequest request,
                                                StreamObserver<AssetPricingResponse> responseObserver) {
                        if (request.getAssetId() == 404L) {
                            responseObserver.onError(Status.NOT_FOUND.withDescription("Missing").asRuntimeException());
                            return;
                        }
                        if (request.getAssetId() == 999L) {
                            try {
                                slowCallLatch.await(5, TimeUnit.SECONDS);
                            } catch (InterruptedException ignored) {
                                Thread.currentThread().interrupt();
                            }
                            return;
                        }
                        responseObserver.onNext(AssetPricingResponse.newBuilder()
                                .setAssetId(request.getAssetId())
                                .setPlatform("STEAM")
                                .setUnitPrice(55.0)
                                .setStorageAccountId(8L)
                                .build());
                        responseObserver.onCompleted();
                    }

                    @Override
                    public void getAssetStock(AssetIdRequest request,
                                              StreamObserver<AssetStockResponse> responseObserver) {
                        responseObserver.onNext(AssetStockResponse.newBuilder()
                                .setAssetId(request.getAssetId())
                                .setName("Dragon Lore")
                                .setAvailableAmount(12L)
                                .build());
                        responseObserver.onCompleted();
                    }

                    @Override
                    public void getStorageAccountStatus(StorageAccountIdRequest request,
                                                        StreamObserver<StorageAccountStatusResponse> responseObserver) {
                        responseObserver.onNext(StorageAccountStatusResponse.newBuilder()
                                .setStorageAccountId(request.getStorageAccountId())
                                .setUsername("steam_vault")
                                .setStatus("FROZEN")
                                .build());
                        responseObserver.onCompleted();
                    }
                };

        Server grpcServer = ServerBuilder.forPort(0)
                .addService(stubService)
                .build()
                .start();

        CatalogPort port = clientConfig.catalogPortAdapter(
                "grpc", "http://localhost:8080", 1000, 1000, "localhost", grpcServer.getPort(), 300
        );
        assertInstanceOf(GrpcCatalogAdapter.class, port);

        try {
            AssetPricingPort.AssetPricingInfo pricing = port.getAssetPricing(1L);
            assertEquals("STEAM", pricing.platform());
            assertEquals(55.0, pricing.unitPrice());

            AssetStockPort.AssetStockInfo stock = port.getAssetStock(1L);
            assertEquals(12L, stock.availableAmount());

            StorageAccountStatusPort.StorageAccountStatusInfo account = port.getStorageAccountStatus(8L);
            assertEquals(AccountStatus.FROZEN, account.status());

            assertThrows(CatalogResourceNotFoundException.class, () -> port.getAssetPricing(404L));
            assertThrows(CatalogServiceUnavailableException.class, () -> port.getAssetPricing(999L));
        } finally {
            slowCallLatch.countDown();
            GrpcCatalogAdapter adapter = (GrpcCatalogAdapter) port;
            adapter.destroy();
            grpcServer.shutdownNow();
        }
    }

    @Test
    @DisplayName("4. GlobalExceptionHandler трансформує винятки адаптерів у 404 та 503")
    void exceptionHandler_mapsAdapterExceptionsTo404And503() {
        GlobalExceptionHandler handler = new GlobalExceptionHandler();

        ResponseEntity<?> notFoundResp = handler.handleCatalogNotFound(
                new CatalogResourceNotFoundException("Asset not found")
        );
        assertEquals(HttpStatus.NOT_FOUND, notFoundResp.getStatusCode());

        ResponseEntity<?> unavailableResp = handler.handleCatalogUnavailable(
                new CatalogServiceUnavailableException("gRPC deadline exceeded", new RuntimeException())
        );
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, unavailableResp.getStatusCode());
    }
}