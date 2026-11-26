package com.example.catalog.controller;

import com.example.catalog.service.StorageAccountService;
import com.example.catalog.service.VirtualAssetService;
import com.example.common.dto.StorageAccountDto;
import com.example.common.dto.VirtualAssetDto;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/internal")
@RequiredArgsConstructor
public class InternalCatalogController {

    private final VirtualAssetService virtualAssetService;
    private final StorageAccountService storageAccountService;

    @GetMapping("/assets/{id}")
    public VirtualAssetDto getAsset(@PathVariable Long id) {
        return virtualAssetService.getById(id);
    }

    @GetMapping("/storage-accounts/{id}")
    public StorageAccountDto getStorageAccount(@PathVariable Long id) {
        return storageAccountService.getById(id);
    }

    @PostMapping("/assets/{id}/reserve")
    public VirtualAssetDto reserveStock(@PathVariable Long id, @RequestParam Long quantity) {
        return virtualAssetService.reserveStock(id, quantity);
    }

    @PostMapping("/assets/{id}/release")
    public VirtualAssetDto releaseStock(@PathVariable Long id, @RequestParam Long quantity) {
        return virtualAssetService.releaseStock(id, quantity);
    }
}