package com.example.catalog.service;

import com.example.catalog.entity.VirtualAsset;
import com.example.catalog.mapper.VirtualAssetMapper;
import com.example.catalog.repository.StorageAccountRepository;
import com.example.catalog.repository.VirtualAssetRepository;
import com.example.common.dto.VirtualAssetDto;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class VirtualAssetServiceTest {

    @Mock
    private VirtualAssetRepository assetRepository;

    @Mock
    private StorageAccountRepository accountRepository;

    @Mock
    private VirtualAssetMapper mapper;

    @InjectMocks
    private VirtualAssetService virtualAssetService;

    @Test
    @DisplayName("reserveStock: списує кількість активів при достатньому залишку")
    void reserveStock_sufficientAmount_deductsAndSaves() {
        VirtualAsset asset = new VirtualAsset();
        asset.setId(1L);
        asset.setAmount(10L);

        VirtualAssetDto dto = new VirtualAssetDto();
        dto.setId(1L);
        dto.setAmount(7L);

        when(assetRepository.findById(1L)).thenReturn(Optional.of(asset));
        when(assetRepository.save(asset)).thenReturn(asset);
        when(mapper.toDto(asset)).thenReturn(dto);

        VirtualAssetDto result = virtualAssetService.reserveStock(1L, 3L);

        assertEquals(7L, asset.getAmount());
        assertEquals(7L, result.getAmount());
        verify(assetRepository).save(asset);
    }

    @Test
    @DisplayName("reserveStock: викидає виняток при нестачі залишків")
    void reserveStock_insufficientAmount_throwsIllegalArgumentException() {
        VirtualAsset asset = new VirtualAsset();
        asset.setId(1L);
        asset.setAmount(2L);

        when(assetRepository.findById(1L)).thenReturn(Optional.of(asset));

        IllegalArgumentException ex = assertThrows(
                IllegalArgumentException.class,
                () -> virtualAssetService.reserveStock(1L, 5L)
        );
        assertTrue(ex.getMessage().contains("Insufficient assets in storage"));
        verify(assetRepository, never()).save(any());
    }

    @Test
    @DisplayName("releaseStock: повертає зарезервовану кількість активів на баланс")
    void releaseStock_validAsset_addsAmountAndSaves() {
        VirtualAsset asset = new VirtualAsset();
        asset.setId(1L);
        asset.setAmount(7L);

        VirtualAssetDto dto = new VirtualAssetDto();
        dto.setId(1L);
        dto.setAmount(10L);

        when(assetRepository.findById(1L)).thenReturn(Optional.of(asset));
        when(assetRepository.save(asset)).thenReturn(asset);
        when(mapper.toDto(asset)).thenReturn(dto);

        VirtualAssetDto result = virtualAssetService.releaseStock(1L, 3L);

        assertEquals(10L, asset.getAmount());
        assertEquals(10L, result.getAmount());
        verify(assetRepository).save(asset);
    }
}