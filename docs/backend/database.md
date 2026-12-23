# ОКО ТПУ: структура БД (PostgreSQL, MVP)

**Актуально на 11.12.2026.** Схема создаётся миграциями Flyway `V1__init.sql` и `V2__monitoring_events.sql` (`backend/src/main/resources/db/migration/`). Этот документ повторяет миграции один в один; при расхождении правы миграции. Применённую миграцию не правим — только новая `V{n+1}`.

## Общие принципы

- Все идентификаторы `bigint` (`generated always as identity`), даты и время `timestamptz`, кроме дня агрегата: там `date`.
- Перечисления — `text` с `CHECK`, не `ENUM` PostgreSQL: новый статус добавляется миграцией без пересоздания типа.
- Внешние ключи по умолчанию `ON DELETE RESTRICT`. Удаление продукта мягкое: статус `archived`, физически данные не стираем.
- Админы задаются конфигом (`OKO_ADMIN_LOGINS`, логин входа по паролю `OKO_ADMIN_LOGIN`); колонки `is_admin` нет.
- Сессий в БД нет: `HttpSession` живёт в памяти приложения.
- Flyway автоматически не откатывается: автообновление на VPS допустимо только с обратно совместимыми миграциями.

## V1: пользователи и владельцы

```sql
CREATE TABLE app_user (
    id          bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    login       text NOT NULL UNIQUE,          -- логин ТПУ
    full_name   text NOT NULL,
    email       text,
    created_at  timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE product (
    id           bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name         text NOT NULL CHECK (length(name) BETWEEN 2 AND 200),
    description  text,
    url          text NOT NULL,
    status       text NOT NULL DEFAULT 'active'
                 CHECK (status IN ('active', 'paused', 'archived')),
    created_by   bigint NOT NULL REFERENCES app_user(id),
    created_at   timestamptz NOT NULL DEFAULT now(),
    updated_at   timestamptz NOT NULL DEFAULT now()
);
-- Уникальность URL только у неархивных продуктов: после архивации можно завести такой же заново.
CREATE UNIQUE INDEX product_url_uq ON product (lower(url)) WHERE status <> 'archived';

CREATE TABLE product_owner (
    product_id  bigint NOT NULL REFERENCES product(id),
    user_id     bigint NOT NULL REFERENCES app_user(id),
    added_at    timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (product_id, user_id)
);
-- Список «моих продуктов» для владельца (добавлен в V1 сверх db.md-проекта).
CREATE INDEX product_owner_user_idx ON product_owner (user_id);
```

Правило «минимум один владелец» проверяется в сервисе в транзакции с `SELECT ... FOR UPDATE` по строке `product`; нарушение — `409 LAST_OWNER`. На уровне БД триггер не делаем.

## V1: сервисы

```sql
CREATE TABLE service (
    id              bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    product_id      bigint NOT NULL REFERENCES product(id),
    name            text NOT NULL,
    url             text,
    monitoring_ref  text,                       -- идентификатор в системе мониторинга
    status          text NOT NULL DEFAULT 'active'
                    CHECK (status IN ('active', 'archived')),
    created_at      timestamptz NOT NULL DEFAULT now()
);
-- Одна проверка мониторинга не может относиться к двум сервисам.
CREATE UNIQUE INDEX service_monitoring_uq ON service (monitoring_ref)
    WHERE monitoring_ref IS NOT NULL;
CREATE INDEX service_product_idx ON service (product_id);
```

`monitoring_ref` уникален глобально. Регистр и символы значимы: `portal-http` и `portal-tcp` — разные ресурсы. При смене `monitoring_ref` текущая лампочка сбрасывается до данных по новому идентификатору; история в `monitoring_event` остаётся.

## V1: ключи и разрешённые сайты

```sql
CREATE TABLE api_key (
    id          bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    product_id  bigint NOT NULL REFERENCES product(id),
    key_type    text NOT NULL CHECK (key_type IN ('public', 'secret')),
    key_prefix  text NOT NULL,                  -- pk_/sk_ и 8 символов (11 всего) для списка
    key_hash    bytea NOT NULL UNIQUE,          -- SHA-256 от ключа, сам ключ не хранится
    created_by  bigint NOT NULL REFERENCES app_user(id),
    created_at  timestamptz NOT NULL DEFAULT now(),
    revoked_at  timestamptz
);
CREATE INDEX api_key_product_idx ON api_key (product_id) WHERE revoked_at IS NULL;

CREATE TABLE allowed_origin (
    id          bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    product_id  bigint NOT NULL REFERENCES product(id),
    origin      text NOT NULL,                  -- канонизированный, например https://lk.tpu.ru
    UNIQUE (product_id, origin)
);
```

Ключ ищется по хэшу (`key_hash UNIQUE`). Публичный ключ тоже хранится как хэш: он не секрет, но перевыпуск работает одинаково для обоих типов, а потерянный ключ не восстанавливается. Origin приводится к виду, в котором браузер шлёт `Origin`: схема и хост в нижнем регистре, порт по умолчанию убирается (`https://LK.tpu.ru:443` → `https://lk.tpu.ru`).

## V1: настройки виджета

```sql
CREATE TABLE widget_settings (
    product_id          bigint PRIMARY KEY REFERENCES product(id),
    question            text NOT NULL DEFAULT 'Как вам сервис?' CHECK (length(question) <= 200),
    ask_interval_days   smallint NOT NULL DEFAULT 14 CHECK (ask_interval_days BETWEEN 1 AND 90),
    comment_threshold   smallint NOT NULL DEFAULT 3 CHECK (comment_threshold BETWEEN 1 AND 5),
    position            text NOT NULL DEFAULT 'bottom-right'
                        CHECK (position IN ('bottom-right', 'bottom-left')),
    widget_enabled      boolean NOT NULL DEFAULT true,
    updated_at          timestamptz NOT NULL DEFAULT now()
);
```

Строка создаётся вместе с продуктом (значения по умолчанию). Отдельной таблицей, а не колонками в `product`: виджет читает настройки часто.

## V1: оценки

```sql
CREATE TABLE rating (
    id           bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    product_id   bigint NOT NULL REFERENCES product(id),
    service_id   bigint REFERENCES service(id),          -- может быть пусто
    score        smallint NOT NULL CHECK (score BETWEEN 1 AND 5),
    scale_max    smallint NOT NULL DEFAULT 5 CHECK (scale_max >= score),
    comment      text CHECK (length(comment) <= 500),
    rater_hash   bytea NOT NULL,                         -- HMAC-SHA256 от идентификатора
    rater_role   text CHECK (rater_role IN ('student', 'staff', 'unknown')),
    page_path    text CHECK (length(page_path) <= 500),
    version      text CHECK (length(version) <= 50),
    source       text NOT NULL CHECK (source IN ('widget', 'api')),
    created_at   timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX rating_product_time_idx ON rating (product_id, created_at DESC);
CREATE INDEX rating_service_time_idx ON rating (service_id, created_at DESC)
    WHERE service_id IS NOT NULL;
CREATE INDEX rating_dedup_idx ON rating (product_id, rater_hash, created_at DESC);
```

- `scale_max` нужен, чтобы шкалу 0–10 можно было добавить без переделки. Сейчас всегда 5.
- `comment` ≤ 500 символов, в БД хранится как есть, экранирование — при выводе.
- `rating_dedup_idx` не уникальный: от гонки двух параллельных запросов одного человека защищает `pg_advisory_xact_lock` по `(product_id, rater_hash)` в транзакции приёма, а не индекс.
- Таблица растёт медленно (десятки тысяч строк в год); партиционирование в MVP не нужно.

## V1: агрегат

```sql
CREATE TABLE rating_daily (
    product_id   bigint NOT NULL REFERENCES product(id),
    service_id   bigint NOT NULL DEFAULT 0,   -- 0 = весь продукт
    day          date   NOT NULL,             -- день по Томску
    cnt          integer NOT NULL DEFAULT 0,
    sum_score    integer NOT NULL DEFAULT 0,
    c1 integer NOT NULL DEFAULT 0,
    c2 integer NOT NULL DEFAULT 0,
    c3 integer NOT NULL DEFAULT 0,
    c4 integer NOT NULL DEFAULT 0,
    c5 integer NOT NULL DEFAULT 0,
    PRIMARY KEY (product_id, service_id, day)
);
```

`service_id` nullable в первичном ключе недопустим, поэтому «весь продукт» — это `0`. При каждой оценке обновляются до двух строк: `(product_id, 0, day)` всегда и `(product_id, service_id, day)`, если сервис указан. Обновление — `INSERT ... ON CONFLICT DO UPDATE` в той же транзакции, что и вставка оценки. Сумма по `rating` и сумма по `rating_daily` сверяются отдельным тестом.

## V1: релизы

```sql
CREATE TABLE release_mark (
    id           bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    product_id   bigint NOT NULL REFERENCES product(id),
    service_id   bigint REFERENCES service(id),
    version      text NOT NULL CHECK (length(version) <= 50),
    title        text NOT NULL CHECK (length(title) <= 200),
    description  text,
    released_at  timestamptz NOT NULL,
    created_by   bigint NOT NULL REFERENCES app_user(id),
    created_at   timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX release_product_time_idx ON release_mark (product_id, released_at);
```

Таблица готова, **модуль релизов в backend не реализован** (пакет `releases` пуст). Окна «до/после» планируется считать на лету из `rating_daily`, поэтому правил обрезки в данных нет.

## V1: мониторинг (последний статус и история)

```sql
CREATE TABLE service_status (            -- последнее известное состояние, одна строка на сервис
    service_id   bigint PRIMARY KEY REFERENCES service(id),
    status       text NOT NULL CHECK (status IN ('up', 'down', 'unknown')),
    response_ms  integer CHECK (response_ms >= 0),
    checked_at   timestamptz NOT NULL,   -- время проверки (из события), не получения
    received_at  timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE service_status_log (        -- история смен состояния (для будущего процента доступности)
    id           bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    service_id   bigint NOT NULL REFERENCES service(id),
    status       text NOT NULL CHECK (status IN ('up', 'down', 'unknown')),
    response_ms  integer,
    checked_at   timestamptz NOT NULL
);
CREATE INDEX service_status_log_idx ON service_status_log (service_id, checked_at DESC);
```

`service_status` отвечает на вопрос «жив ли сейчас»; `service_status_log` — история для процента доступности (пока не считается). Запись в лог добавляется только при смене статуса. Периодическая чистка лога — не реализована; решение о сроке хранения (например, 90 дней) — за заказчиком.

## V1: служебное

```sql
CREATE TABLE audit_log (                 -- кто что менял: ключи, владельцы, продукт
    id          bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id     bigint REFERENCES app_user(id),
    action      text NOT NULL,
    object_type text NOT NULL,
    object_id   bigint,
    details     jsonb,
    created_at  timestamptz NOT NULL DEFAULT now()
);
```

Пишут `KeyService`, `OwnerService`, `ProductService`, `OriginService`. В `details` нет текстов оценок и персональных данных.

## V2: журнал push-событий мониторинга

`monitoring_event` — это **входящие** события от отправителя мониторинга. Обратного канала (наш опрос их API)
нет: таблица заполняется только через `POST /api/v1/status/events`. Если Pull API появится, его данные будут
проходить ту же логику применения (обновление `service_status` только более новой проверкой), а журнал останется
журналом доставленных событий.


```sql
-- Persistent receipt and idempotency ledger for at-least-once monitoring delivery.
CREATE TABLE monitoring_event (
    event_id     uuid PRIMARY KEY,
    resource_id  text NOT NULL,
    payload      jsonb NOT NULL,
    checked_at   timestamptz NOT NULL,
    event_type   text NOT NULL CHECK (event_type IN ('STATUS_CHANGED', 'HEARTBEAT')),
    service_id   bigint REFERENCES service(id),
    received_at  timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX monitoring_event_unbound_idx ON monitoring_event (resource_id, checked_at)
    WHERE service_id IS NULL;

-- При равном checked_at переход STATUS_CHANGED важнее HEARTBEAT.
ALTER TABLE service_status ADD COLUMN event_type text NOT NULL DEFAULT 'STATUS_CHANGED'
    CHECK (event_type IN ('STATUS_CHANGED', 'HEARTBEAT'));
```

Журнал хранит все принятые события, включая непривязанные к сервису. Уникальный `event_id` обеспечивает идемпотентность: повтор с тем же содержимым — `200 duplicate`, с другим — `409`. Автоматической очистки журнала нет: так повтор после длительного простоя остаётся идемпотентным. Неизвестный `resource_id` привязывается к сервису позже — при создании сервиса или назначении `monitoring_ref`.

## V3: кастомизация виджета

```sql
ALTER TABLE widget_settings
    ADD COLUMN accent_color text NOT NULL DEFAULT '#177b2d'
        CHECK (accent_color ~ '^#[0-9a-fA-F]{6}$'),
    ADD COLUMN allow_screenshots boolean NOT NULL DEFAULT false,
    ADD COLUMN follow_up_questions text NOT NULL DEFAULT '[]';

ALTER TABLE rating
    ADD COLUMN answers jsonb NOT NULL DEFAULT '[]'::jsonb;

CREATE TABLE rating_attachment (
    id           bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    rating_id    bigint NOT NULL REFERENCES rating(id) ON DELETE CASCADE,
    content_type text NOT NULL CHECK (content_type IN ('image/jpeg', 'image/png')),
    data         bytea NOT NULL CHECK (octet_length(data) <= 614400),
    created_at   timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX rating_attachment_rating_idx ON rating_attachment (rating_id);
```

Доп. вопросы хранятся JSON-строкой: их немного (до трёх), а читаются они только вместе с настройками и при приёме оценки. В `rating.answers` лежит снимок вопроса и ответа; так старые отзывы не меняют смысл после правки вопросов.

Скриншоты клиент сжимает в браузере (JPEG, до 600 КБ каждый) и присылает base64 в JSON. Backend читает размеры из заголовка до полного декодирования, отсекает ширину или высоту больше 1600 пикселей и перекодирует файл в JPEG. Одновременно сервер обрабатывает не более двух изображений; при занятости обоих слотов ответ — `429` с `Retry-After`. Байты хранятся в `rating_attachment`. Доступ к вложению проверяется по продукту и сессии панели.

## V4: версии настроек и очистка вложений

```sql
ALTER TABLE widget_settings ADD COLUMN version bigint NOT NULL DEFAULT 1;

CREATE TABLE widget_settings_history (
    product_id          bigint NOT NULL REFERENCES product(id),
    version             bigint NOT NULL,
    allow_screenshots   boolean NOT NULL,
    follow_up_questions text NOT NULL,
    created_at          timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (product_id, version)
);

CREATE INDEX rating_attachment_created_idx ON rating_attachment (created_at);
```

Перед сохранением настроек backend увеличивает `version` и кладёт снимок доп. вопросов и разрешения скриншотов в `widget_settings_history`. Форма помнит версию, с которой открылась. Старый снимок принимается в течение 30 минут после появления следующей версии (по её `created_at`); последующие изменения этот срок не продлевают. Просроченная или неизвестная версия возвращает `400` с полем `settingsVersion`, и виджет предлагает обновить форму. Текущая версия срока действия не имеет.

Старые скриншоты удаляет фоновая задача: `oko.attachments.retention` (по умолчанию 180 дней). Общий объём вложений ограничен `oko.attachments.max-bytes` (по умолчанию 512 МБ); при превышении приём оценки со скриншотами возвращает `VALIDATION_ERROR` с полем `screenshots`. Лимит на одну оценку — два скриншота по 600 КБ.

## Что вынесено в код, а не в БД

- Лимит «одна оценка за 14 дней» — запрос по `rating_dedup_idx` под advisory-lock, отдельной таблицы нет.
- Лимиты частоты — в памяти приложения (MVP, один экземпляр). Для нескольких экземпляров понадобится Redis.
- Сессии — в памяти приложения; после рестарта backend все входят заново.
- Секреты (HMAC-секрет, токен мониторинга, пароль админа) — только в переменных окружения; в БД не лежат.

## Что нужно решить

1. **Срок хранения `rating` и `audit_log`** — ничего не удаляем, нужно решение заказчика.
2. **Срок хранения `service_status_log` и `monitoring_event`** — журналы растут бесконечно; предложение: 90 дней для лога статусов, 180 дней для журнала событий (после согласования).
3. **Автобэкап** — `pg_dump` ежедневно, хранение 14 дней, копия вне VPS (сейчас только инструкция в `docs/deploy/deployment-guide.md`).
4. **Дедупликация через `rater_hash`** работает только при стабильном идентификаторе; до SSO оценивающих это UUID браузера, поэтому повторы возможны — это осознанное решение MVP.
