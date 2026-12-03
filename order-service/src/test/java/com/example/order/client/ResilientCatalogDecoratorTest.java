package com.example.order.client;

import com.example.order.config.ResilienceEventsLoggerConfig;
import com.example.order.exception.CatalogCircuitOpenException;
import com.example.order.exception.CatalogResourceNotFoundException;
import com.example.order.exception.CatalogServiceUnavailableException;
import com.example.order.exception.GlobalExceptionHandler;
import com.example.order.port.AssetPricingPort;
import com.example.order.port.CatalogPort;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.springboot3.circuitbreaker.autoconfigure.CircuitBreakerAutoConfiguration;
import io.github.resilience4j.springboot3.retry.autoconfigure.RetryAutoConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.TestPropertySource;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@SpringBootTest(classes = ResilientCatalogDecoratorTest.TestConfig.class)
@ImportAutoConfiguration({
        RetryAutoConfiguration.class,
        CircuitBreakerAutoConfiguration.class
})
@TestPropertySource(properties = {
        "resilience4j.retry.retry-aspect-order=399",
        "resilience4j.retry.instances.catalogService.max-attempts=3",
        "resilience4j.retry.instances.catalogService.wait-duration=10ms",
        "resilience4j.retry.instances.catalogService.retry-exceptions[0]=com.example.order.exception.CatalogServiceUnavailableException",
        "resilience4j.retry.instances.catalogService.ignore-exceptions[0]=com.example.order.exception.CatalogResourceNotFoundException",
        "resilience4j.retry.instances.catalogService.ignore-exceptions[1]=io.github.resilience4j.circuitbreaker.CallNotPermittedException",
        "resilience4j.circuitbreaker.circuit-breaker-aspect-order=400",
        "resilience4j.circuitbreaker.instances.catalogService.sliding-window-type=COUNT_BASED",
        "resilience4j.circuitbreaker.instances.catalogService.sliding-window-size=4",
        "resilience4j.circuitbreaker.instances.catalogService.minimum-number-of-calls=4",
        "resilience4j.circuitbreaker.instances.catalogService.failure-rate-threshold=50",
        "resilience4j.circuitbreaker.instances.catalogService.wait-duration-in-open-state=60s",
        "resilience4j.circuitbreaker.instances.catalogService.permitted-number-of-calls-in-half-open-state=2",
        "resilience4j.circuitbreaker.instances.catalogService.record-exceptions[0]=com.example.order.exception.CatalogServiceUnavailableException",
        "resilience4j.circuitbreaker.instances.catalogService.ignore-exceptions[0]=com.example.order.exception.CatalogResourceNotFoundException"
})
class ResilientCatalogDecoratorTest {

    @Configuration
    @Import(ResilienceEventsLoggerConfig.class)
    static class TestConfig {

        @Bean("rawCatalogDelegate")
        public CatalogPort rawCatalogDelegate() {
            return mock(CatalogPort.class);
        }

        @Bean("resilientCatalogPort")
        public CatalogPort resilientCatalogPort(@Qualifier("rawCatalogDelegate") CatalogPort delegate) {
            return new ResilientCatalogPortDecorator(delegate);
        }
    }

    @Autowired
    @Qualifier("rawCatalogDelegate")
    private CatalogPort delegate;

    @Autowired
    @Qualifier("resilientCatalogPort")
    private CatalogPort resilientPort;

    @Autowired
    private CircuitBreakerRegistry circuitBreakerRegistry;

    @BeforeEach
    void resetState() {
        reset(delegate);
        circuitBreakerRegistry.circuitBreaker("catalogService").reset();
    }

    @Test
    @DisplayName("1. Retry: повторює тимчасову помилку (503) до успішного результату")
    void retry_transientFailure_retriesAndSucceeds() {
        AssetPricingPort.AssetPricingInfo expected =
                new AssetPricingPort.AssetPricingInfo(1L, "ROBLOX", 25.0, 2L);

        when(delegate.getAssetPricing(1L))
                .thenThrow(new CatalogServiceUnavailableException("Timeout 1", null))
                .thenThrow(new CatalogServiceUnavailableException("Timeout 2", null))
                .thenReturn(expected);

        AssetPricingPort.AssetPricingInfo result = resilientPort.getAssetPricing(1L);

        assertEquals(expected, result);
        verify(delegate, times(3)).getAssetPricing(1L);
    }

    @Test
    @DisplayName("2. Retry & CB: помилка 404 (NotFound) не повторюється і не зараховується як збій вимикача")
    void notFound_isNotRetriedAndDoesNotTripCircuitBreaker() {
        when(delegate.getAssetPricing(404L))
                .thenThrow(new CatalogResourceNotFoundException("Not found"));

        for (int i = 0; i < 5; i++) {
            assertThrows(CatalogResourceNotFoundException.class, () -> resilientPort.getAssetPricing(404L));
        }

        verify(delegate, times(5)).getAssetPricing(404L);
        CircuitBreaker cb = circuitBreakerRegistry.circuitBreaker("catalogService");
        assertEquals(CircuitBreaker.State.CLOSED, cb.getState());
    }

    @Test
    @DisplayName("3. CircuitBreaker & Fallback: розмикається при серії збоїв, відхиляє виклики з CatalogCircuitOpenException (503) та замикається після успішних проб")
    void circuitBreaker_opensOnFailures_rejectsWithFallback_andClosesAfterRecovery() {
        when(delegate.getAssetPricing(9L))
                .thenThrow(new CatalogServiceUnavailableException("Connection refused", null));

        assertThrows(CatalogServiceUnavailableException.class, () -> resilientPort.getAssetPricing(9L));
        assertThrows(CatalogCircuitOpenException.class, () -> resilientPort.getAssetPricing(9L));

        CircuitBreaker cb = circuitBreakerRegistry.circuitBreaker("catalogService");
        assertEquals(CircuitBreaker.State.OPEN, cb.getState());

        reset(delegate);
        CatalogCircuitOpenException openEx = assertThrows(
                CatalogCircuitOpenException.class,
                () -> resilientPort.getAssetPricing(9L)
        );
        verifyNoInteractions(delegate);

        GlobalExceptionHandler handler = new GlobalExceptionHandler();
        ResponseEntity<?> response = handler.handleCatalogCircuitOpen(openEx);
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, response.getStatusCode());

        cb.transitionToHalfOpenState();
        AssetPricingPort.AssetPricingInfo recovered =
                new AssetPricingPort.AssetPricingInfo(9L, "STEAM", 50.0, 4L);
        when(delegate.getAssetPricing(9L)).thenReturn(recovered);

        assertEquals(recovered, resilientPort.getAssetPricing(9L));
        assertEquals(recovered, resilientPort.getAssetPricing(9L));
        assertEquals(CircuitBreaker.State.CLOSED, cb.getState());
    }
}