package com.example.order.audit;

import com.example.order.config.JpaAuditingConfig;
import com.example.order.entity.CustomRevisionEntity;
import com.example.order.entity.DeliveryOrder;
import org.hibernate.envers.Audited;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class OrderAuditingTest {

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("1. AuditorAware: повертає SYSTEM без користувача та preferred_username із JWT")
    void resolveAuditor_handlesMissingAndJwtUser() {
        assertEquals("SYSTEM", JpaAuditingConfig.resolveCurrentAuditor());

        Jwt jwt = new Jwt(
                "token",
                Instant.now(),
                Instant.now().plusSeconds(300),
                Map.of("alg", "RS256"),
                Map.of("sub", "u-1", "preferred_username", "user2")
        );
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(jwt, null, List.of())
        );

        assertEquals("user2", JpaAuditingConfig.resolveCurrentAuditor());
    }

    @Test
    @DisplayName("2. DeliveryOrder має @Audited, а UserRevisionListener фіксує автора")
    void deliveryOrder_isAuditedAndRevisionCapturesAuthor() {
        assertTrue(DeliveryOrder.class.isAnnotationPresent(Audited.class));

        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("user2", null, List.of())
        );
        CustomRevisionEntity rev = new CustomRevisionEntity();
        new CustomRevisionEntity.UserRevisionListener().newRevision(rev);

        assertEquals("user2", rev.getUsername());
    }
}