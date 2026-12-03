package com.example.order.service;

import com.example.order.dto.AdminOrdersReportPrintDto;
import com.example.order.dto.OrderInvoicePrintDto;
import com.example.order.entity.DeliveryOrder;
import com.example.order.exception.ReportGenerationException;
import com.example.order.repository.DeliveryOrderRepository;
import com.openhtmltopdf.pdfboxout.PdfRendererBuilder;
import freemarker.template.Configuration;
import freemarker.template.Template;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.StringWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class PdfReportService {

    private static final DateTimeFormatter DATE_TIME_FMT = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm:ss");

    private final Configuration freemarkerConfig;
    private final DeliveryOrderRepository orderRepository;

    @Value("${app.reporting.font-path:fonts/arial.ttf}")
    private String fontPath;

    @Value("${app.reporting.max-pdf-rows:50}")
    private int maxPdfRows;

    @Value("${app.reporting.storage-dir:generated-reports}")
    private String storageDir;

    @Value("${app.reporting.timezone:Europe/Kyiv}")
    private String timezone;

    @PostConstruct
    public void verifyFontOnStartup() {
        ClassPathResource fontResource = new ClassPathResource(fontPath);
        if (!fontResource.exists()) {
            throw new IllegalStateException("Обов'язковий PDF-шрифт не знайдено у classpath: " + fontPath);
        }
        try (InputStream is = fontResource.getInputStream()) {
            if (is.read() == -1) {
                throw new IllegalStateException("PDF-шрифт порожній: " + fontPath);
            }
        } catch (IOException e) {
            throw new IllegalStateException("Не вдалося прочитати PDF-шрифт: " + fontPath, e);
        }
        log.info("[Reporting] Шрифт '{}' перевірено та готовий до вбудовування у PDF", fontPath);
    }

    public byte[] generateOrderInvoicePdf(Long orderId) {
        DeliveryOrder order = orderRepository.findById(orderId)
                .orElseThrow(() -> new RuntimeException("Order not found with id: " + orderId));
        OrderInvoicePrintDto dto = buildInvoicePrintDto(order, "Рахунок-квитанція замовлення", "INV-" + order.getId());
        return renderPdf("order-invoice.ftlh", Map.of("doc", dto));
    }

    public byte[] getOrGenerateIdempotentCertificatePdf(Long orderId) {
        Path dir = Path.of(storageDir).toAbsolutePath().normalize();
        Path targetFile = dir.resolve("order_confirmation_" + orderId + ".pdf").normalize();

        if (Files.exists(targetFile)) {
            try {
                log.info("[Reporting Idempotency] Повернення вже збереженого PDF з диска: {}", targetFile);
                return Files.readAllBytes(targetFile);
            } catch (IOException e) {
                throw new ReportGenerationException("Не вдалося прочитати збережений PDF-документ", e);
            }
        }

        DeliveryOrder order = orderRepository.findById(orderId)
                .orElseThrow(() -> new RuntimeException("Order not found with id: " + orderId));
        OrderInvoicePrintDto dto = buildInvoicePrintDto(order, "Підтвердження доставки замовлення", "CONF-" + order.getId());
        byte[] pdfBytes = renderPdf("order-invoice.ftlh", Map.of("doc", dto));

        try {
            Files.createDirectories(dir);
            Files.write(targetFile, pdfBytes);
            log.info("[Reporting Idempotency] Згенеровано та збережено новий PDF на диск: {}", targetFile);
            return pdfBytes;
        } catch (IOException e) {
            throw new ReportGenerationException("Не вдалося зберегти PDF-документ на диск", e);
        }
    }

    public byte[] generateAdminOrdersReportPdf() {
        long totalCount = orderRepository.count();
        if (totalCount > maxPdfRows) {
            throw new IllegalArgumentException(
                    "Кількість записів (" + totalCount + ") перевищує ліміт для PDF-звіту (" + maxPdfRows + "). Використайте CSV-експорт."
            );
        }

        List<DeliveryOrder> orders = orderRepository.findAll();
        ZoneId zoneId = ZoneId.of(timezone);
        String nowFormatted = ZonedDateTime.now(zoneId).format(DATE_TIME_FMT);

        double grandTotal = orders.stream()
                .mapToDouble(o -> o.getTotalPrice() != null ? o.getTotalPrice() : 0.0)
                .sum();

        List<AdminOrdersReportPrintDto.OrderRowDto> rows = orders.stream()
                .map(o -> new AdminOrdersReportPrintDto.OrderRowDto(
                        o.getId(),
                        o.getCustomerTag(),
                        o.getPlatform(),
                        o.getStatus().name(),
                        o.getQuantity(),
                        formatMoney(o.getTotalPrice() != null ? o.getTotalPrice() : 0.0),
                        formatInstant(o.getCreatedAt(), zoneId)
                ))
                .toList();

        AdminOrdersReportPrintDto reportDto = new AdminOrdersReportPrintDto(
                nowFormatted,
                timezone,
                rows.size(),
                formatMoney(grandTotal),
                rows
        );

        return renderPdf("orders-admin-report.ftlh", Map.of("report", reportDto));
    }

    public byte[] renderPdf(String templateName, Map<String, Object> model) {
        try {
            Template template = freemarkerConfig.getTemplate(templateName);
            StringWriter writer = new StringWriter();
            template.process(model, writer);
            String xhtml = writer.toString();

            ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
            PdfRendererBuilder builder = new PdfRendererBuilder();
            builder.useFastMode();
            builder.useFont(() -> {
                try {
                    return new ClassPathResource(fontPath).getInputStream();
                } catch (IOException e) {
                    throw new RuntimeException("Не вдалося завантажити шрифт " + fontPath, e);
                }
            }, "ReportFont");
            builder.withHtmlContent(xhtml, null);
            builder.toStream(outputStream);
            builder.run();

            return outputStream.toByteArray();
        } catch (Exception e) {
            log.error("[Reporting] Помилка рендерингу PDF (шаблон='{}'): {}", templateName, e.getMessage());
            throw new ReportGenerationException("Не вдалося сформувати PDF-документ: " + e.getMessage(), e);
        }
    }

    public OrderInvoicePrintDto buildInvoicePrintDto(DeliveryOrder order, String title, String docNumber) {
        ZoneId zoneId = ZoneId.of(timezone);
        String generatedAt = ZonedDateTime.now(zoneId).format(DATE_TIME_FMT);

        long quantity = order.getQuantity() != null ? order.getQuantity() : 0L;
        double subtotal = order.getTotalPrice() != null ? order.getTotalPrice() : 0.0;
        double unitPrice = quantity > 0 ? subtotal / quantity : 0.0;

        int discountPercent = quantity >= 5 ? 10 : (quantity >= 3 ? 5 : 0);
        double discountAmount = Math.round(subtotal * discountPercent) / 100.0;
        double finalTotal = Math.max(0.0, subtotal - discountAmount);

        OrderInvoicePrintDto.InvoiceLineDto line = new OrderInvoicePrintDto.InvoiceLineDto(
                1,
                "Віртуальний актив #" + order.getVirtualAssetId() + " (" + order.getPlatform() + ")",
                quantity,
                formatMoney(unitPrice),
                formatMoney(subtotal)
        );

        return new OrderInvoicePrintDto(
                title,
                docNumber,
                generatedAt,
                timezone,
                order.getCustomerTag(),
                order.getPlatform(),
                order.getStatus().name(),
                List.of(line),
                formatMoney(subtotal),
                discountPercent,
                formatMoney(discountAmount),
                formatMoney(finalTotal)
        );
    }

    private String formatMoney(double value) {
        return String.format(Locale.US, "%.2f", value);
    }

    private String formatInstant(Instant instant, ZoneId zoneId) {
        if (instant == null) {
            return "-";
        }
        return ZonedDateTime.ofInstant(instant, zoneId).format(DATE_TIME_FMT);
    }
}