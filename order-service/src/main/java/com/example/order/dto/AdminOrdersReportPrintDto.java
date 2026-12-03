package com.example.order.dto;

import java.util.List;

public record AdminOrdersReportPrintDto(
        String formattedGeneratedAt,
        String timeZone,
        int totalCount,
        String grandTotalFormatted,
        List<OrderRowDto> rows
) {
    public record OrderRowDto(
            Long id,
            String customerTag,
            String platform,
            String status,
            long quantity,
            String totalPriceFormatted,
            String createdAtFormatted
    ) {
    }
}