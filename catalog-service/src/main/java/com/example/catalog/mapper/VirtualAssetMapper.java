package com.example.catalog.mapper;

import com.example.common.dto.VirtualAssetDto;
import com.example.catalog.entity.VirtualAsset;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring")
public interface VirtualAssetMapper {

    @Mapping(source = "storageAccount.id", target = "storageAccountId")
    VirtualAssetDto toDto(VirtualAsset entity);

    @Mapping(source = "storageAccountId", target = "storageAccount.id")
    VirtualAsset toEntity(VirtualAssetDto dto);
}