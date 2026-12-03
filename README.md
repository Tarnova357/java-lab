# Лабораторна робота №10. Resilience

## Resilience4j для міжсервісних викликів

Порт взаємодії CatalogPort (AssetPricingPort, AssetStockPort, StorageAccountStatusPort) огорнуто декоратором ResilientCatalogPortDecorator, при цьому сервіси та контролери не залежать від типів Resilience4j.

Механізм Retry повторює лише тимчасові збої CatalogServiceUnavailableException та ігнорує помилки відсутності ресурсу CatalogResourceNotFoundException і CallNotPermittedException. Механізм Circuit Breaker відстежує збої в ковзному вікні, не зараховує 404 як збій, розмикається при перевищенні порогу відмов та переходить через HALF_OPEN назад у CLOSED після успішних пробних викликів. Fallback перетворює CallNotPermittedException на власний виняток CatalogCircuitOpenException, який GlobalExceptionHandler повертає клієнту зі статусом 503 та поясненням причини.

Усі числові параметри (кількість спроб, затримка, розмір вікна, мінімальна кількість викликів, поріг відмов, тривалість стану OPEN, кількість проб у HALF_OPEN) винесені в order-service/src/main/resources/application.yml. Конфігурація ResilienceEventsLoggerConfig реєструє слухачі подій для логування кожної повторної спроби та кожного переходу стану вимикача.

## Ключ ідемпотентності

Ендпоінт створення замовлення POST /api/orders приймає заголовок Idempotency-Key. Перший успішний запит зберігає серіалізовану відповідь у таблиці idempotency_records із прив'язкою до ідентифікатора поточного користувача, а повторний запит цього ж користувача з тим самим ключем повертає збережену відповідь без створення дубліката.

Однаковий ключ від різних користувачів обробляється як два окремі запити. Помилкові відповіді (зокрема 5xx) не зберігаються, що дозволяє повторити запит. Запити без заголовка Idempotency-Key виконуються у звичайному режимі без звернення до таблиці ідемпотентності.

## Блокування запланованого завдання ShedLock

Додано заплановане завдання OrderStatsAuditScheduler з анотацією @Scheduled, захищене @SchedulerLock. Провайдер блокувань JdbcTemplateLockProvider налаштовано в SchedulerLockConfig зі збереженням стану блокування у таблиці shedlock (міграція Liquibase).

## Перевірка

Запуск модульних тестів виконується командою .\mvnw.cmd test. До цієї лабораторної роботи належать тести order-service/src/test/java/com/example/order/client/ResilientCatalogDecoratorTest.java, order-service/src/test/java/com/example/order/aspect/IdempotencyUserBoundTest.java, order-service/src/test/java/com/example/order/scheduler/ShedLockSchedulerTest.java, order-service/src/test/java/com/example/order/annotation/IdempotencyResolverTest.java та order-service/src/test/java/com/example/order/aspect/AspectsUnitTest.java.

У Docker перевірено роботу Retry, розмикання та відновлення Circuit Breaker із поверненням 503 через Fallback, ідемпотентність POST /api/orders для різних користувачів і виконання @Scheduled методу лише на одному з двох запущених інстансів order-service.