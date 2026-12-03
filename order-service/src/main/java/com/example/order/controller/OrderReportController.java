package com.example.order.controller;

import com.example.order.entity.DeliveryOrder;
import com.example.order.repository.DeliveryOrderRepository;
import com.example.order.service.PdfReportService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

import java.io.BufferedWriter;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;

@RestController
@RequiredArgsConstructor
public class OrderReportController {

    private static final int CSV_PAGE_SIZE = 100;

    private final PdfReportService pdfReportService;
    private final DeliveryOrderRepository orderRepository;

    @PreAuthorize("hasAnyRole('USER', 'ADMIN')")
    @GetMapping(value = "/api/orders/{id}/invoice.pdf", produces = MediaType.APPLICATION_PDF_VALUE)
    public ResponseEntity<byte[]> downloadOrderInvoice(@PathVariable Long id) {
        byte[] pdfBytes = pdfReportService.generateOrderInvoicePdf(id);
        return pdfResponse(pdfBytes, "order_invoice_" + id + ".pdf");
    }

    @PreAuthorize("hasAnyRole('USER', 'ADMIN')")
    @GetMapping(value = "/api/orders/{id}/confirmation.pdf", produces = MediaType.APPLICATION_PDF_VALUE)
    public ResponseEntity<byte[]> downloadIdempotentConfirmation(@PathVariable Long id) {
        byte[] pdfBytes = pdfReportService.getOrGenerateIdempotentCertificatePdf(id);
        return pdfResponse(pdfBytes, "order_confirmation_" + id + ".pdf");
    }

    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping(value = "/api/admin/reports/orders.pdf", produces = MediaType.APPLICATION_PDF_VALUE)
    public ResponseEntity<byte[]> downloadAdminOrdersPdf() {
        byte[] pdfBytes = pdfReportService.generateAdminOrdersReportPdf();
        return pdfResponse(pdfBytes, "orders_admin_report.pdf");
    }

    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping(value = "/api/admin/reports/orders.csv", produces = "text/csv; charset=UTF-8")
    public ResponseEntity<StreamingResponseBody> streamAdminOrdersCsv() {
        StreamingResponseBody stream = outputStream -> {
            outputStream.write(new byte[]{(byte) 0xEF, (byte) 0xBB, (byte) 0xBF});
            try (BufferedWriter writer = new BufferedWriter(new OutputStreamWriter(outputStream, StandardCharsets.UTF_8))) {
                writer.write("id,customerTag,platform,status,quantity,totalPrice,virtualAssetId,createdBy,createdAt");
                writer.newLine();

                int pageNumber = 0;
                Page<DeliveryOrder> page;
                do {
                    page = orderRepository.findAll(PageRequest.of(pageNumber, CSV_PAGE_SIZE, Sort.by("id").ascending()));
                    for (DeliveryOrder order : page.getContent()) {
                        writer.write(String.join(",",
                                safeCsv(order.getId()),
                                safeCsv(order.getCustomerTag()),
                                safeCsv(order.getPlatform()),
                                safeCsv(order.getStatus()),
                                safeCsv(order.getQuantity()),
                                safeCsv(order.getTotalPrice()),
                                safeCsv(order.getVirtualAssetId()),
                                safeCsv(order.getCreatedBy()),
                                safeCsv(order.getCreatedAt())
                        ));
                        writer.newLine();
                    }
                    writer.flush();
                    pageNumber++;
                } while (page.hasNext());
            }
        };

        HttpHeaders headers = new HttpHeaders();
        headers.setContentDisposition(ContentDisposition.attachment().filename("orders_report.csv").build());
        headers.setContentType(MediaType.parseMediaType("text/csv; charset=UTF-8"));

        return ResponseEntity.ok()
                .headers(headers)
                .body(stream);
    }

    private ResponseEntity<byte[]> pdfResponse(byte[] pdfBytes, String filename) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_PDF);
        headers.setContentDisposition(ContentDisposition.attachment().filename(filename).build());
        headers.setContentLength(pdfBytes.length);
        return ResponseEntity.ok()
                .headers(headers)
                .body(pdfBytes);
    }

    private String safeCsv(Object value) {
        if (value == null) {
            return "";
        }
        String text = value.toString();
        if (text.contains(",") || text.contains("\"") || text.contains("\n") || text.contains("\r")) {
            return "\"" + text.replace("\"", "\"\"") + "\"";
        }
        return text;
    }
}