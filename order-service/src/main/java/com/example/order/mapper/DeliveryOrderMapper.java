package com.example.order.mapper;

import com.example.common.dto.DeliveryOrderDto;
import com.example.order.entity.DeliveryOrder;
import org.mapstruct.Mapper;

@Mapper(componentModel = "spring")
public interface DeliveryOrderMapper {
    DeliveryOrderDto toDto(DeliveryOrder entity);
    DeliveryOrder toEntity(DeliveryOrderDto dto);
}