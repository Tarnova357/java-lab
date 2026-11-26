package com.example.catalog.mapper;

import com.example.common.dto.StorageAccountDto;
import com.example.catalog.entity.StorageAccount;
import org.mapstruct.Mapper;

@Mapper(componentModel = "spring")
public interface StorageAccountMapper {
    StorageAccountDto toDto(StorageAccount entity);
    StorageAccount toEntity(StorageAccountDto dto);
}