# Лабораторна робота №12. Reporting

## PDF-документ замовлення (FreeMarker та openhtmltopdf)

У order-service підключено FreeMarker та openhtmltopdf-pdfbox. Шаблон рахунку-квитанції order-invoice.ftlh містить шапку, таблицю позицій і підсумок, а стилі винесено в окремий файл report-styles.css та підключено через #include.

Шаблон приймає не сутність, а DTO для друку OrderInvoicePrintDto. Дати з часовим поясом Europe/Kyiv, знижки та підсумки обчислюються в Java у PdfReportService. Для підтримки українського тексту вбудовано шрифт fonts/arial.ttf, наявність якого перевіряється під час старту програми у @PostConstruct. Помилка шаблону або рендерингу повертає 500 через ReportGenerationException без формування напівпорожнього файлу.

Реалізовано у файлах: order-service/src/main/resources/templates/reports/order-invoice.ftlh, order-service/src/main/resources/templates/reports/report-styles.css, order-service/src/main/resources/fonts/arial.ttf, order-service/src/main/java/com/example/order/dto/OrderInvoicePrintDto.java, order-service/src/main/java/com/example/order/service/PdfReportService.java, order-service/src/main/java/com/example/order/exception/ReportGenerationException.java, order-service/src/main/java/com/example/order/exception/GlobalExceptionHandler.java.

## Адміністративний PDF-звіт та потоковий CSV-експорт

Для ролі ADMIN реалізовано PDF-звіт зі списком замовлень (GET /api/admin/reports/orders.pdf) за шаблоном orders-admin-report.ftlh із нумерацією сторінок та повторенням заголовка таблиці на кожній сторінці. При перевищенні ліміту app.reporting.max-pdf-rows повертається 400 із пропозицією використати CSV.

Потоковий експорт CSV (GET /api/admin/reports/orders.csv) реалізовано через StreamingResponseBody із постраничним читанням із БД, щоб не перевантажувати пам'ять сервісу.

Реалізовано у файлах: order-service/src/main/resources/templates/reports/orders-admin-report.ftlh, order-service/src/main/java/com/example/order/dto/AdminOrdersReportPrintDto.java, order-service/src/main/java/com/example/order/controller/OrderReportController.java, order-service/src/main/resources/application.yml.

## Ідемпотентний PDF-документ

Ендпоінт GET /api/orders/{id}/confirmation.pdf генерує PDF-підтвердження при першому запиті та зберігає його у директорію app.reporting.storage-dir (змонтовану як Docker volume order_reports_data). Після перезапуску контейнера order-service клієнту повертається вже збережений файл без повторної генерації.

Реалізовано у файлах: order-service/src/main/java/com/example/order/service/PdfReportService.java, order-service/src/main/java/com/example/order/controller/OrderReportController.java, docker-compose.yml.

## Перевірка

Модульні тести запускаються командою .\mvnw.cmd test і знаходяться у файлі order-service/src/test/java/com/example/order/service/PdfReportServiceTest.java.