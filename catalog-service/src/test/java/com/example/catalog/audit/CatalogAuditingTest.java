package com.example.catalog.audit;

import com.example.catalog.config.JpaAuditingConfig;
import com.example.catalog.entity.CustomRevisionEntity;
import com.example.catalog.entity.StorageAccount;
import com.example.catalog.entity.VirtualAsset;
import org.hibernate.envers.Audited;
import org.hibernate.envers.NotAudited;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;

import java.lang.reflect.Field;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class CatalogAuditingTest {

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("1. AuditorAware: повертає SYSTEM, коли користувач відсутній або анонімний")
    void resolveAuditor_whenNoUserOrAnonymous_returnsSystem() {
        SecurityContextHolder.clearContext();
        assertEquals("SYSTEM", JpaAuditingConfig.resolveCurrentAuditor());

        SecurityContextHolder.getContext().setAuthentication(
                new AnonymousAuthenticationToken("key", "anonymousUser", List.of(new SimpleGrantedAuthority("ROLE_ANONYMOUS")))
        );
        assertEquals("SYSTEM", JpaAuditingConfig.resolveCurrentAuditor());
    }

    @Test
    @DisplayName("2. AuditorAware: повертає preferred_username із JWT або ім'я із SecurityContext")
    void resolveAuditor_whenAuthenticated_returnsUsername() {
        Jwt jwt = new Jwt(
                "token-value",
                Instant.now(),
                Instant.now().plusSeconds(300),
                Map.of("alg", "RS256"),
                Map.of("sub", "sub-123", "preferred_username", "admin_user")
        );
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(jwt, null, List.of())
        );
        assertEquals("admin_user", JpaAuditingConfig.resolveCurrentAuditor());

        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("BATCH_IMPORT", null, List.of())
        );
        assertEquals("BATCH_IMPORT", JpaAuditingConfig.resolveCurrentAuditor());
    }

    @Test
    @DisplayName("3. Envers: StorageAccount і VirtualAsset мають @Audited, а assetType виключено через @NotAudited")
    void enversAnnotations_configuredCorrectly() throws NoSuchFieldException {
        assertTrue(StorageAccount.class.isAnnotationPresent(Audited.class));
        assertTrue(VirtualAsset.class.isAnnotationPresent(Audited.class));

        Field assetTypeField = VirtualAsset.class.getDeclaredField("assetType");
        assertTrue(assetTypeField.isAnnotationPresent(NotAudited.class));

        Field unitPriceField = VirtualAsset.class.getDeclaredField("unitPrice");
        assertFalse(unitPriceField.isAnnotationPresent(NotAudited.class));
    }

    @Test
    @DisplayName("4. UserRevisionListener: записує поточного автора в CustomRevisionEntity")
    void revisionListener_populatesAuthorFromSecurityContext() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("BATCH_IMPORT", null, List.of())
        );

        CustomRevisionEntity revEntity = new CustomRevisionEntity();
        new CustomRevisionEntity.UserRevisionListener().newRevision(revEntity);

        assertEquals("BATCH_IMPORT", revEntity.getUsername());
    }
}