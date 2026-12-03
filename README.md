# Лабораторна робота №9. Interservice communication

## Порти та адаптери

Взаємодія між order-service та catalog-service винесена за три порти в пакеті com.example.order.port: AssetPricingPort отримує ціну, платформу та ID сховища при оновленні замовлення (PUT /api/orders/{id}), AssetStockPort перевіряє залишок активу при підтвердженні замовлення (POST /api/orders/{id}/confirm), а StorageAccountStatusPort перевіряє статус сховища під час підтвердження замовлення та в аспекті ActiveStorageValidationAspect.

Реалізовано два взаємозамінні адаптери: HttpCatalogAdapter використовує декларативний клієнт @HttpExchange (CatalogHttpExchangeClient) з явними тайм-аутами підключення та читання, а GrpcCatalogAdapter працює через CatalogQueryServiceGrpc із дедлайном (withDeadlineAfter) на кожен виклик.

## Контракт, конфігурація та помилки

Контракт common/src/main/proto/catalog_query.proto генерує Java-класи під час збірки Maven у директорію target/generated-sources/protobuf.

gRPC-сервер (CatalogGrpcServiceImpl, CatalogGrpcServerLifecycle) у catalog-service за замовчуванням вимкнений (catalog.grpc.server.enabled=false), запускається на порту 9090 та повертає статус NOT_FOUND, якщо запис відсутній.

Режим клієнта задається властивістю catalog.client.transport (http або grpc). При передачі невідомого значення додаток зупиняється під час старту з IllegalStateException. Технічні помилки обох адаптерів перетворюються на CatalogResourceNotFoundException (404 Not Found) та CatalogServiceUnavailableException (503 Service Unavailable) у GlobalExceptionHandler.

## Перевірка

Модульні тести (catalog-service/src/test/java/com/example/catalog/grpc/CatalogGrpcServiceImplTest.java та order-service/src/test/java/com/example/order/client/CatalogAdaptersTest.java  (.\mvnw.cmd test) )     перевіряють gRPC-сервер, обидва клієнтські адаптери, таймаути та дедлайни, мапінг помилок 404 і 503, а також валідацію конфігурації. У Docker перевірено роботу в режимах grpc і http, відповідь 404 для неіснуючого активу та 503 при зупинці catalog-service.