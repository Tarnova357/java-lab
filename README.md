# Лабораторна робота №8. Message brokers

## Брокер і конфігурація

Для асинхронної взаємодії між `order-service` та `catalog-service` у `docker-compose.yml` додано брокер RabbitMQ (`rabbitmq:3-management`, порти `5672` та `15672`).

Адреса брокера в обох сервісах береться зі змінної середовища `${RABBITMQ_HOST:localhost}`: у Docker передається ім'я сервісу `rabbitmq`, а при локальному запуску з IDE використовується `localhost`. Для збереження повідомлень при зупинці споживача створено durable-exchange `asset-hub.events` і три durable-черги (`catalog.order-created.queue`, `catalog.order-cancelled.queue`, `order.storage-status-changed.queue`).

Сервіси не залежать від класів один одного та обмінюються лише спільними DTO подій із модуля `common`: `OrderCreatedEvent`, `OrderCancelledEvent` та `StorageAccountStatusChangedEvent`.

## Реалізовані бізнес-дії

У межах цих трьох дій прямі HTTP-виклики між сервісами відсутні:

- Оформлення замовлення (`POST /api/orders`): `order-service` зберігає замовлення зі статусом `PENDING` і публікує `OrderCreatedEvent`. `catalog-service` отримує подію та списує залишок `amount` у `VirtualAsset`.
- Скасування замовлення (`POST /api/orders/{id}/cancel`): `order-service` змінює статус на `CANCELLED` і публікує `OrderCancelledEvent`. `catalog-service` повертає кількість активу на баланс.
- Зміна статусу сховища (`PUT /api/storage-accounts/{id}`): при зміні статусу `StorageAccount` (наприклад, на `FROZEN` або `BANNED`) `catalog-service` публікує `StorageAccountStatusChangedEvent`. `order-service` отримує подію та скасовує пов'язані `PENDING`-замовлення.

## Транзакційність та ідемпотентність

- Публікація подій у RabbitMQ виконується в `OrderEventPublisher` та `CatalogEventPublisher` через `@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)`, тому при помилці або rollback транзакції повідомлення не відправляється.
- Для захисту від повторної обробки через Liquibase додано таблицю `processed_events` в обох БД. `CatalogEventConsumer` та `OrderEventConsumer` перевіряють `eventId` перед обробкою й ігнорують дублікати.

## Перевірка

- `.\mvnw.cmd test` проходить успішно для всіх модулів; ідемпотентність підтверджена модульними тестами `CatalogEventConsumerTest` і `OrderEventConsumerTest`, а відсутність HTTP-викликів і публікації при помилці — у `DeliveryOrderServiceTest`.
- У Docker перевірено роботу при зупиненому `catalog-service`: `order-service` продовжує приймати замовлення, події накопичуються в черзі RabbitMQ, а після повторного запуску `catalog-service` обидві події обробляються.