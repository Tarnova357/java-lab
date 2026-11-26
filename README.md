# Лабораторна робота №7. Multi-module Maven

## Структура проєкту

### Батьківський `pom.xml`

Кореневий `pom.xml` має `<packaging>pom</packaging>` і підключає три модулі: `common`, `catalog-service` та `order-service`. Спільні залежності (`lombok`, `spring-boot-starter-test`) і налаштування `maven-compiler-plugin` для MapStruct/Lombok винесені сюди, щоб не дублювати їх у дочірніх POM-файлах. Збірка та тести для всіх модулів запускаються однією командою `mvn verify` з кореня проєкту.

### Модуль `common`

Звичайний JAR-модуль без `main`-класу, бізнес-логіки та `spring-boot-maven-plugin`. Містить лише спільні DTO (`StorageAccountDto`, `VirtualAssetDto`, `DeliveryOrderDto`, `OrderSettlementDto`) і Enum-и (`AccountStatus`, `OrderStatus`), якими обмінюються сервіси.

### Сервіси `catalog-service` та `order-service`

Обидва модулі зібрані як окремі Spring Boot застосунки зі своїм `main`-класом, `pom.xml` (з `spring-boot-maven-plugin`), `application.yml`, міграціями Liquibase, тестами та `Dockerfile`:

* **`catalog-service` (порт `8080`, БД `catalog_db`):** робота зі сховищами (`StorageAccount`) і віртуальними активами (`VirtualAsset`), щоденний Quartz-звіт інвентаризації (`StorageInventoryReportJob`) та внутрішні ендпоінти `/api/internal/**` для резервування і повернення залишків.
* **`order-service` (порт `8082`, БД `order_db`):** замовлення (`DeliveryOrder`), AOP-аспекти (`IdempotencyAspect`, `CustomerTagMaskingAspect`, `ActiveStorageValidationAspect`), асинхронна логістика і генерація ZIP-квитанцій (`OrderLogisticsAsyncService`), Quartz-очищення прострочених замовлень (`PendingOrdersExpirationJob`). До каталогу звертається через HTTP-клієнт `CatalogClient`, без прямої залежності на `catalog-service` у `pom.xml`.

### Перевірка

* `mvn dependency:tree "-Dincludes=com.example"` показує, що `catalog-service` та `order-service` не залежать один від одного і підключають лише `com.example:common`.
* `mvn verify` з кореня репозиторію збирає всі модулі та проходить 34 тести (9 у `catalog-service` і 25 в `order-service`).