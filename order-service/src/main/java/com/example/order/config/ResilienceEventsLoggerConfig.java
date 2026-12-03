package com.example.order.config;

import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.retry.RetryRegistry;
import io.github.resilience4j.spring6.circuitbreaker.configure.CircuitBreakerAspect;
import io.github.resilience4j.spring6.circuitbreaker.configure.CircuitBreakerConfigurationProperties;
import io.github.resilience4j.spring6.fallback.FallbackDecorators;
import io.github.resilience4j.spring6.fallback.FallbackExecutor;
import io.github.resilience4j.spring6.retry.configure.RetryAspect;
import io.github.resilience4j.spring6.retry.configure.RetryConfigurationProperties;
import io.github.resilience4j.spring6.spelresolver.DefaultSpelResolver;
import io.github.resilience4j.spring6.spelresolver.SpelResolver;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.EnableAspectJAutoProxy;
import org.springframework.core.StandardReflectionParameterNameDiscoverer;
import org.springframework.expression.spel.standard.SpelExpressionParser;

import java.util.List;

@Slf4j
@Configuration
@EnableAspectJAutoProxy(proxyTargetClass = true)
@RequiredArgsConstructor
public class ResilienceEventsLoggerConfig {

    private final RetryRegistry retryRegistry;
    private final CircuitBreakerRegistry circuitBreakerRegistry;

    @Bean
    @ConditionalOnMissingBean(SpelResolver.class)
    public SpelResolver resilienceSpelResolver(ApplicationContext applicationContext) {
        return new DefaultSpelResolver(
                new SpelExpressionParser(),
                new StandardReflectionParameterNameDiscoverer(),
                applicationContext
        );
    }

    @Bean
    @ConditionalOnMissingBean(FallbackExecutor.class)
    public FallbackExecutor resilienceFallbackExecutor(SpelResolver resilienceSpelResolver) {
        return new FallbackExecutor(resilienceSpelResolver, new FallbackDecorators(List.of()));
    }

    @Bean
    @ConditionalOnMissingBean(RetryAspect.class)
    public RetryAspect retryAspect(RetryConfigurationProperties retryProperties,
                                   FallbackExecutor resilienceFallbackExecutor,
                                   SpelResolver resilienceSpelResolver) {
        return new RetryAspect(
                retryProperties,
                retryRegistry,
                List.of(),
                resilienceFallbackExecutor,
                resilienceSpelResolver,
                null
        );
    }

    @Bean
    @ConditionalOnMissingBean(CircuitBreakerAspect.class)
    public CircuitBreakerAspect circuitBreakerAspect(CircuitBreakerConfigurationProperties cbProperties,
                                                     FallbackExecutor resilienceFallbackExecutor,
                                                     SpelResolver resilienceSpelResolver) {
        return new CircuitBreakerAspect(
                cbProperties,
                circuitBreakerRegistry,
                List.of(),
                resilienceFallbackExecutor,
                resilienceSpelResolver
        );
    }

    @PostConstruct
    public void registerEventListeners() {
        retryRegistry.retry("catalogService").getEventPublisher()
                .onRetry(event -> log.warn(
                        "[Resilience4j Retry] Спроба #{} для '{}' після помилки: {}",
                        event.getNumberOfRetryAttempts(),
                        event.getName(),
                        event.getLastThrowable() != null ? event.getLastThrowable().getMessage() : "unknown"
                ));

        circuitBreakerRegistry.circuitBreaker("catalogService").getEventPublisher()
                .onStateTransition(event -> log.warn(
                        "[Resilience4j CircuitBreaker] Зміна стану '{}': {} -> {}",
                        event.getCircuitBreakerName(),
                        event.getStateTransition().getFromState(),
                        event.getStateTransition().getToState()
                ));
    }
}