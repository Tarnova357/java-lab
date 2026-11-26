package com.example.order.annotation;

import com.example.order.config.IdempotencyKeyArgumentResolver;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.MethodParameter;
import org.springframework.web.context.request.NativeWebRequest;

import java.lang.reflect.Method;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class IdempotencyResolverTest {

    @Mock
    private NativeWebRequest webRequest;

    private IdempotencyKeyArgumentResolver idempotencyResolver;

    @BeforeEach
    void setUp() {
        idempotencyResolver = new IdempotencyKeyArgumentResolver();
    }

    @Test
    @DisplayName("IdempotencyKeyResolver: підтримує лише аргументи @IdempotencyKey типу String")
    void idempotencyResolver_supportsParameterCorrectly() throws NoSuchMethodException {
        Method method = SampleController.class.getMethod("sampleMethod", String.class, String.class, Long.class);

        MethodParameter annotatedString = new MethodParameter(method, 0);
        MethodParameter regularString = new MethodParameter(method, 1);
        MethodParameter annotatedNonString = new MethodParameter(method, 2);

        assertTrue(idempotencyResolver.supportsParameter(annotatedString));
        assertFalse(idempotencyResolver.supportsParameter(regularString));
        assertFalse(idempotencyResolver.supportsParameter(annotatedNonString));
    }

    @Test
    @DisplayName("IdempotencyKeyResolver: повертає значення заголовка Idempotency-Key")
    void idempotencyResolver_returnsHeaderValueWhenPresent() {
        when(webRequest.getHeader("Idempotency-Key")).thenReturn("custom-uuid-key-12345");

        Object result = idempotencyResolver.resolveArgument(null, null, webRequest, null);

        assertEquals("custom-uuid-key-12345", result);
    }

    @Test
    @DisplayName("IdempotencyKeyResolver: генерує UUID, якщо заголовок відсутній")
    void idempotencyResolver_generatesUuidWhenHeaderMissing() {
        when(webRequest.getHeader("Idempotency-Key")).thenReturn(null);

        Object result = idempotencyResolver.resolveArgument(null, null, webRequest, null);

        assertNotNull(result);
        assertInstanceOf(String.class, result);
        assertEquals(36, ((String) result).length());
    }

    @SuppressWarnings("unused")
    private static class SampleController {
        public void sampleMethod(@IdempotencyKey String key, String regularParam, @IdempotencyKey Long invalidType) {
        }
    }
}