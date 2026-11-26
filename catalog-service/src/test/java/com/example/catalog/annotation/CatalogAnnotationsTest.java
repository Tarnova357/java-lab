package com.example.catalog.annotation;

import com.example.catalog.entity.StorageAccount;
import com.example.catalog.repository.StorageAccountRepository;
import com.example.common.dto.VirtualAssetDto;
import jakarta.validation.ConstraintValidatorContext;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.ResponseStatus;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CatalogAnnotationsTest {

    @Mock
    private StorageAccountRepository storageAccountRepository;

    @Mock
    private ConstraintValidatorContext validatorContext;

    @InjectMocks
    private PlatformMatchValidator platformMatchValidator;

    @Test
    @DisplayName("PlatformMatchValidator: повертає true, якщо платформи активу та сховища збігаються")
    void platformMatch_matchingPlatforms_returnsTrue() {
        StorageAccount account = new StorageAccount();
        account.setId(1L);
        account.setPlatform("ROBLOX");

        VirtualAssetDto dto = new VirtualAssetDto();
        dto.setStorageAccountId(1L);
        dto.setPlatform("ROBLOX");

        when(storageAccountRepository.findById(1L)).thenReturn(Optional.of(account));

        assertTrue(platformMatchValidator.isValid(dto, validatorContext));
    }

    @Test
    @DisplayName("PlatformMatchValidator: повертає false, коли платформи різняться")
    void platformMatch_mismatchedPlatforms_returnsFalse() {
        StorageAccount account = new StorageAccount();
        account.setId(1L);
        account.setPlatform("ROBLOX");

        VirtualAssetDto dto = new VirtualAssetDto();
        dto.setStorageAccountId(1L);
        dto.setPlatform("STEAM");

        when(storageAccountRepository.findById(1L)).thenReturn(Optional.of(account));

        assertFalse(platformMatchValidator.isValid(dto, validatorContext));
    }

    @Test
    @DisplayName("PlatformMatchValidator: повертає false, якщо акаунт сховища не існує")
    void platformMatch_accountNotFound_returnsFalse() {
        VirtualAssetDto dto = new VirtualAssetDto();
        dto.setStorageAccountId(999L);
        dto.setPlatform("ROBLOX");

        when(storageAccountRepository.findById(999L)).thenReturn(Optional.empty());

        assertFalse(platformMatchValidator.isValid(dto, validatorContext));
    }

    @Test
    @DisplayName("PostCreatedJsonMapping: містить потрібні мета-анотації")
    void postCreatedJsonMapping_containsMetaAnnotations() {
        Class<PostCreatedJsonMapping> annotationClass = PostCreatedJsonMapping.class;

        assertTrue(annotationClass.isAnnotationPresent(RequestMapping.class));
        assertTrue(annotationClass.isAnnotationPresent(ResponseStatus.class));

        RequestMapping requestMapping = annotationClass.getAnnotation(RequestMapping.class);
        assertArrayEquals(new RequestMethod[]{RequestMethod.POST}, requestMapping.method());
        assertArrayEquals(new String[]{MediaType.APPLICATION_JSON_VALUE}, requestMapping.produces());

        ResponseStatus responseStatus = annotationClass.getAnnotation(ResponseStatus.class);
        assertEquals(HttpStatus.CREATED, responseStatus.value());
    }
}