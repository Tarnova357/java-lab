package com.example.order.config;

import com.example.order.client.ResilientCatalogPortDecorator;
import com.example.order.client.grpc.GrpcCatalogAdapter;
import com.example.order.client.http.CatalogHttpExchangeClient;
import com.example.order.client.http.HttpCatalogAdapter;
import com.example.order.port.CatalogPort;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.support.RestClientAdapter;
import org.springframework.web.service.invoker.HttpServiceProxyFactory;

import java.time.Duration;

@Slf4j
@Configuration
public class CatalogClientConfig {

    @Bean
    public CatalogPort catalogPortAdapter(
            @Value("${catalog.client.transport:http}") String transport,
            @Value("${catalog.service.url:http://localhost:8080}") String restBaseUrl,
            @Value("${catalog.client.http.connect-timeout-ms:2000}") int connectTimeoutMs,
            @Value("${catalog.client.http.read-timeout-ms:3000}") int readTimeoutMs,
            @Value("${catalog.grpc.client.host:localhost}") String grpcHost,
            @Value("${catalog.grpc.client.port:9090}") int grpcPort,
            @Value("${catalog.grpc.client.deadline-ms:2000}") long grpcDeadlineMs) {

        CatalogPort rawAdapter = createRawAdapter(
                transport, restBaseUrl, connectTimeoutMs, readTimeoutMs, grpcHost, grpcPort, grpcDeadlineMs
        );
        return new ResilientCatalogPortDecorator(rawAdapter);
    }

    public CatalogPort createRawAdapter(
            String transport,
            String restBaseUrl,
            int connectTimeoutMs,
            int readTimeoutMs,
            String grpcHost,
            int grpcPort,
            long grpcDeadlineMs) {

        String normalized = transport == null ? "" : transport.trim().toLowerCase();

        return switch (normalized) {
            case "http" -> {
                log.info("[Catalog Client] Активовано HTTP-адаптер (url={}, connectTimeout={}ms, readTimeout={}ms)",
                        restBaseUrl, connectTimeoutMs, readTimeoutMs);
                SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
                requestFactory.setConnectTimeout(Duration.ofMillis(connectTimeoutMs));
                requestFactory.setReadTimeout(Duration.ofMillis(readTimeoutMs));

                RestClient restClient = RestClient.builder()
                        .baseUrl(restBaseUrl)
                        .requestFactory(requestFactory)
                        .build();

                HttpServiceProxyFactory factory = HttpServiceProxyFactory
                        .builderFor(RestClientAdapter.create(restClient))
                        .build();

                CatalogHttpExchangeClient exchangeClient = factory.createClient(CatalogHttpExchangeClient.class);
                yield new HttpCatalogAdapter(exchangeClient);
            }
            case "grpc" -> {
                log.info("[Catalog Client] Активовано gRPC-адаптер (host={}, port={}, deadline={}ms)",
                        grpcHost, grpcPort, grpcDeadlineMs);
                yield new GrpcCatalogAdapter(grpcHost, grpcPort, grpcDeadlineMs);
            }
            default -> throw new IllegalStateException(
                    "Invalid catalog.client.transport value: '" + transport + "'. Supported values: 'http', 'grpc'."
            );
        };
    }
}