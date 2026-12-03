package com.example.catalog.grpc;

import io.grpc.Server;
import io.grpc.ServerBuilder;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.SmartLifecycle;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.concurrent.TimeUnit;

@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "catalog.grpc.server.enabled", havingValue = "true")
public class CatalogGrpcServerLifecycle implements SmartLifecycle {

    private final CatalogGrpcServiceImpl grpcService;

    @Value("${catalog.grpc.server.port:9090}")
    private int port;

    private Server server;
    private volatile boolean running = false;

    @Override
    public void start() {
        try {
            server = ServerBuilder.forPort(port)
                    .addService(grpcService)
                    .build()
                    .start();
            running = true;
            log.info("[gRPC Server] Запущено на порту {}", port);
        } catch (IOException e) {
            throw new IllegalStateException("Не вдалося запустити gRPC сервер на порту " + port, e);
        }
    }

    @Override
    public void stop() {
        if (server != null) {
            log.info("[gRPC Server] Зупинка сервера на порту {}...", port);
            server.shutdown();
            try {
                if (!server.awaitTermination(5, TimeUnit.SECONDS)) {
                    server.shutdownNow();
                }
            } catch (InterruptedException e) {
                server.shutdownNow();
                Thread.currentThread().interrupt();
            }
            running = false;
            log.info("[gRPC Server] Зупинено");
        }
    }

    @Override
    public boolean isRunning() {
        return running;
    }
}