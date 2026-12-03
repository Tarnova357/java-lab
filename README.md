# Лабораторна робота №11. Auditing

## Spring Data Auditing

До StorageAccount, VirtualAsset та DeliveryOrder додано поля createdAt, createdBy, updatedAt, updatedBy. AuditorAware бере користувача із SecurityContext (JWT/OIDC), а за його відсутності підставляє SYSTEM.

Реалізовано у файлах: catalog-service/src/main/java/com/example/catalog/config/JpaAuditingConfig.java, order-service/src/main/java/com/example/order/config/JpaAuditingConfig.java, catalog-service/src/main/java/com/example/catalog/entity/StorageAccount.java, catalog-service/src/main/java/com/example/catalog/entity/VirtualAsset.java, order-service/src/main/java/com/example/order/entity/DeliveryOrder.java.

## Історія змін Hibernate Envers

Для всіх трьох сутностей увімкнено @Audited із таблицею ревізій revinfo (версія, час, автор). Поле VirtualAsset.assetType виключено через @NotAudited, оскільки це статичний тип товару, який не впливає на залишки чи ціну. Історія доступна для ADMIN через GET /api/admin/audit/storage-accounts/{id}, /virtual-assets/{id} та /orders/{id}.

Реалізовано у файлах: catalog-service/src/main/java/com/example/catalog/entity/CustomRevisionEntity.java, order-service/src/main/java/com/example/order/entity/CustomRevisionEntity.java, catalog-service/src/main/java/com/example/catalog/controller/AuditHistoryController.java, order-service/src/main/java/com/example/order/controller/OrderAuditHistoryController.java.

## Spring Batch імпорт CSV

Реалізовано chunk-oriented імпорт CSV (importVirtualAssetsJob) із розміром чанку та лімітом пропусків із application.yml. Processor створює нові записи, оновлює змінені та фільтрує незмінені (повертає null). Некоректні рядки пропускаються з логуванням номера рядка й причини. Імпорт виконується під identity BATCH_IMPORT.

Запуск через POST /api/admin/assets/import повертає 202 та executionId, блокує path traversal і повторний імпорт того самого файлу (409; параметр force=true для примусового перезапуску). Статус і лічильники (read, write, filter, skip) повертає GET /api/admin/assets/import/{executionId}.

Реалізовано у файлах: catalog-service/src/main/java/com/example/catalog/config/AssetBatchConfig.java, catalog-service/src/main/resources/application.yml, catalog-service/src/main/java/com/example/catalog/batch/AssetCsvItemProcessor.java, catalog-service/src/main/java/com/example/catalog/batch/AssetImportSkipListener.java, catalog-service/src/main/java/com/example/catalog/controller/AssetBatchImportController.java.

## Міграції та перевірка

Усі таблиці аудиту (revinfo, storage_account_aud, virtual_asset_aud, delivery_order_aud), audit-колонки та таблиці метаданих Spring Batch створюються виключно міграціями Liquibase: catalog-service/src/main/resources/db/changelog/db.changelog-master.xml, catalog-service/src/main/resources/db/changelog/batch-tables.xml, order-service/src/main/resources/db/changelog/db.changelog-master.xml.

Модульні тести запускаються командою .\mvnw.cmd test і знаходяться у файлах: catalog-service/src/test/java/com/example/catalog/audit/CatalogAuditingTest.java, catalog-service/src/test/java/com/example/catalog/batch/AssetBatchUnitTest.java, order-service/src/test/java/com/example/order/audit/OrderAuditingTest.java.