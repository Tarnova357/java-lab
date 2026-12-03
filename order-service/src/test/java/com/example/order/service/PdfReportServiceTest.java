package com.example.order.service;

import com.example.common.enums.OrderStatus;
import com.example.order.dto.OrderInvoicePrintDto;
import com.example.order.entity.DeliveryOrder;
import com.example.order.exception.ReportGenerationException;
import com.example.order.repository.DeliveryOrderRepository;
import freemarker.cache.ClassTemplateLoader;
import freemarker.template.Configuration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.test.util.ReflectionTestUtils;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PdfReportServiceTest {

    private DeliveryOrderRepository orderRepository;
    private Configuration freemarkerConfig;
    private PdfReportService pdfReportService;

    @TempDir
    Path tempStorageDir;

    @BeforeEach
    void setUp() {
        orderRepository = mock(DeliveryOrderRepository.class);
        freemarkerConfig = new Configuration(Configuration.VERSION_2_3_32);
        freemarkerConfig.setTemplateLoader(new ClassTemplateLoader(PdfReportService.class, "/templates/reports"));
        freemarkerConfig.setDefaultEncoding("UTF-8");

        pdfReportService = createService(50);
    }

    private PdfReportService createService(int maxPdfRows) {
        PdfReportService service = new PdfReportService(freemarkerConfig, orderRepository);
        ReflectionTestUtils.setField(service, "fontPath", "fonts/arial.ttf");
        ReflectionTestUtils.setField(service, "maxPdfRows", maxPdfRows);
        ReflectionTestUtils.setField(service, "storageDir", tempStorageDir.toString());
        ReflectionTestUtils.setField(service, "timezone", "Europe/Kyiv");
        return service;
    }

    private DeliveryOrder sampleOrder(Long id, long qty, double totalPrice) {
        DeliveryOrder order = new DeliveryOrder();
        order.setId(id);
        order.setCustomerTag("Клієнт_Тест");
        order.setPlatform("ROBLOX");
        order.setStatus(OrderStatus.COMPLETED);
        order.setQuantity(qty);
        order.setTotalPrice(totalPrice);
        order.setVirtualAssetId(10L);
        order.setCreatedAt(Instant.now());
        return order;
    }

    @Test
    @DisplayName("1. Перевірка шрифту при старті: проходить для наявного arial.ttf і падає для відсутнього")
    void verifyFontOnStartup_validatesFontExistence() {
        assertDoesNotThrow(() -> pdfReportService.verifyFontOnStartup());

        ReflectionTestUtils.setField(pdfReportService, "fontPath", "fonts/missing_font.ttf");
        assertThrows(IllegalStateException.class, () -> pdfReportService.verifyFontOnStartup());
    }

    @Test
    @DisplayName("2. Генерація рахунку PDF: розраховує знижку в Java і повертає валідний PDF (%PDF-)")
    void generateOrderInvoicePdf_calculatesDiscountAndProducesValidPdf() {
        DeliveryOrder order = sampleOrder(101L, 5L, 100.0);
        when(orderRepository.findById(101L)).thenReturn(Optional.of(order));

        OrderInvoicePrintDto dto = pdfReportService.buildInvoicePrintDto(order, "Рахунок", "INV-101");
        assertEquals(10, dto.discountPercent());
        assertEquals("10.00", dto.discountAmountFormatted());
        assertEquals("90.00", dto.finalTotalFormatted());
        assertEquals("Europe/Kyiv", dto.timeZone());

        byte[] pdf = pdfReportService.generateOrderInvoicePdf(101L);
        assertNotNull(pdf);
        assertTrue(pdf.length > 500);
        assertEquals("%PDF-", new String(pdf, 0, 5, StandardCharsets.US_ASCII));
    }

    @Test
    @DisplayName("3. Адмінський PDF-звіт: генерує список у межах ліміту та кидає помилку при перевищенні ліміту")
    void generateAdminOrdersReportPdf_enforcesMaxRowsLimit() {
        when(orderRepository.count()).thenReturn(2L);
        when(orderRepository.findAll()).thenReturn(List.of(
                sampleOrder(1L, 2L, 50.0),
                sampleOrder(2L, 4L, 120.0)
        ));

        byte[] pdf = pdfReportService.generateAdminOrdersReportPdf();
        assertTrue(pdf.length > 500);
        assertEquals("%PDF-", new String(pdf, 0, 5, StandardCharsets.US_ASCII));

        PdfReportService strictService = createService(1);
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class, strictService::generateAdminOrdersReportPdf);
        assertTrue(ex.getMessage().contains("перевищує ліміт"));
    }

    @Test
    @DisplayName("4. Помилка шаблону: кидає ReportGenerationException замість напівпорожнього файлу")
    void renderPdf_missingTemplate_throwsReportGenerationException() {
        assertThrows(ReportGenerationException.class,
                () -> pdfReportService.renderPdf("non-existent-template.ftlh", Map.of()));
    }

    @Test
    @DisplayName("5. Ідемпотентний PDF: зберігається на диск і після перезапуску повертається без повторної генерації")
    void idempotentCertificatePdf_savedAndReusedAfterRestart() {
        DeliveryOrder order = sampleOrder(77L, 3L, 60.0);
        when(orderRepository.findById(77L)).thenReturn(Optional.of(order));

        byte[] firstBytes = pdfReportService.getOrGenerateIdempotentCertificatePdf(77L);
        Path savedFile = tempStorageDir.resolve("order_confirmation_77.pdf");
        assertTrue(Files.exists(savedFile));
        verify(orderRepository, times(1)).findById(77L);

        PdfReportService restartedService = createService(50);
        byte[] secondBytes = restartedService.getOrGenerateIdempotentCertificatePdf(77L);

        assertArrayEquals(firstBytes, secondBytes);
        verify(orderRepository, times(1)).findById(77L);
    }
}