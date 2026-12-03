package com.example.order.dto;

import java.util.List;

public record OrderInvoicePrintDto(
        String documentTitle,
        String documentNumber,
        String formattedGeneratedAt,
        String timeZone,
        String customerTag,
        String platform,
        String statusLabel,
        List<InvoiceLineDto> lines,
        String subtotalFormatted,
        int discountPercent,
        String discountAmountFormatted,
        String finalTotalFormatted
) {
    public record InvoiceLineDto(
            int lineNumber,
            String description,
            long quantity,
            String unitPriceFormatted,
            String lineTotalFormatted
    ) {
    }
}