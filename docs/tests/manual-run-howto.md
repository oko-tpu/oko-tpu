# Ручной прогон: как поднять стенд и с чего начать

Короткая шпаргалка. Подробности по кейсам — в `deliverables/OKO_ManualRun.xlsx`.

## 1. Что поднимаем

Нужен **стенд целиком** (не только backend), потому что ручные кейсы проверяют панель, виджет на чужих сайтах и nginx.

```bash
cd deploy
cp .env.example .env
```

Заполнить в `.env` — без этих трёх compose не стартует:

```bash
OKO_DB_PASSWORD=$(openssl rand -base64 24)
OKO_RATER_HMAC_SECRET=$(openssl rand -base64 48)
OKO_PUBLIC_ORIGIN=http://localhost        # для локального, без / в конце
```

Плюс для входа в панель (AUTH-01):

```bash
OKO_ADMIN_LOGIN=qa-admin
OKO_ADMIN_PASSWORD=$(openssl rand -base64 18)   # минимум 16 символов, иначе backend не стартует
```

Плюс для мониторинга (MON-кейсы):

```bash
OKO_MONITORING_EVENT_TOKEN=$(openssl rand -hex 32)
```

Запомни значения — они понадобятся при прохождении.

```bash
docker compose up -d --build
```

Проверка, что поднялось:

```bash
curl -s localhost/actuator/health     # ждём 200
```

## 2. Известные ловушки (сэкономят час)

| Ловушка | Что делать |
|---|---|
| **Стенд не умеет SSO** | `docker-compose.yml` не передаёт `OKO_TPU_CLIENT_ID/SECRET`. `AUTH-13`, `SSO-*` → сразу ставь **Заблокирован**, не пытайся настроить |
| **Статика не собрана** | Панель и виджет берутся из `../../deploy/static`. Если панель не открывается — сначала `cd frontend && npm run build:deploy` и скопировать в `deploy/static` (см. `docs/deploy/deployment-guide.md`) |
| **Порт занят** | `OKO_HTTP_PORT=8081` в `.env` |
| **`/v3/api-docs` открыт** | Это **нормально для dev**, проверка закрытости — только на `prod`-профиле. Не записывай как баг на локальном стенде |
| **Сбросить всё** | `docker compose down -v && docker compose up -d` (удалит БД) |

## 3. Порядок прохода

В таблице строки уже отсортированы: **P0 (красные) → P1 (жёлтые) → P2**.

**Начни с этих шести** — они проверяют, что стенд вообще живой, и без них остальные бессмысленны:

1. `AUTH-01` — вход админа по паролю (без него никуда не попадёшь)
2. `OPS-02` — чистый запуск compose
3. `UI-01` — главный сквозной сценарий: продукт → ключ → код виджета → оценка → отзыв в панели
4. `DASH-05` — дашборд в трёх состояниях
5. `SEC-03` — IDOR: чужие идентификаторы
6. `RATE-15` — сверка `rating` и `rating_daily` (SQL)

Если эти шесть прошли — пиши, продолжим остальные.

## 3.5. Сверка агрегатов (RATE-15) — готовый SQL

Кейс RATE-15 требует SQL-сверки. Раньше в нём стояла битая ссылка «(см. GUIDE)» — файла GUIDE нет. Теперь SQL лежит прямо в кейсе (колонка «Данные»). Запускать после всех остальных кейсов, когда оценки уже накопились:

```bash
docker exec -i oko-db-1 psql -U oko -d oko < check.sql
```

Сам запрос (пустой результат = сходится):

```sql
WITH real AS (
  SELECT product_id,
         coalesce(service_id, 0) AS service_id,
         (created_at AT TIME ZONE 'Asia/Tomsk')::date AS day,
         count(*) AS cnt, sum(score) AS sum_score,
         count(*) FILTER (WHERE score = 1) AS c1,
         count(*) FILTER (WHERE score = 2) AS c2,
         count(*) FILTER (WHERE score = 3) AS c3,
         count(*) FILTER (WHERE score = 4) AS c4,
         count(*) FILTER (WHERE score = 5) AS c5
  FROM rating GROUP BY 1, 2, 3
)
SELECT coalesce(d.product_id, r.product_id) AS product_id,
       coalesce(d.service_id, r.service_id) AS service_id,
       coalesce(d.day, r.day)               AS day,
       coalesce(d.cnt, 0)       AS daily_cnt,  coalesce(r.cnt, 0)       AS real_cnt,
       coalesce(d.sum_score, 0) AS daily_sum,  coalesce(r.sum_score, 0) AS real_sum
FROM rating_daily d
FULL OUTER JOIN real r
  ON r.product_id = d.product_id
 AND r.service_id = d.service_id
 AND r.day = d.day
WHERE coalesce(d.cnt, 0)       <> coalesce(r.cnt, 0)
   OR coalesce(d.sum_score, 0) <> coalesce(r.sum_score, 0)
   OR coalesce(d.c1, 0) <> coalesce(r.c1, 0)
   OR coalesce(d.c2, 0) <> coalesce(r.c2, 0)
   OR coalesce(d.c3, 0) <> coalesce(r.c3, 0)
   OR coalesce(d.c4, 0) <> coalesce(r.c4, 0)
   OR coalesce(d.c5, 0) <> coalesce(r.c5, 0);
```

**Важно:** `rating_daily` разбита по `(product_id, service_id, day)`, поэтому сверять надо по всем трём, а не только по продукту. Оценка сервиса (service_id=7) и оценка продукта (service_id=0) лежат в разных строках агрегата.

Проверено на пяти сценариях: совпадение, отсутствующая запись, расхождение суммы, лишняя запись, перепутанный service_id — ловит все.

## 4. Что писать в таблицу

| Колонка | Правило |
|---|---|
| **Результат** | Выпадающий список: `Успешно` / `Провал` / `Заблокирован` / `Пропущен` |
| **ФР** | Обязательно при `Провал`: что получилось вместо ОР. Без ФР дефект не заведут |
| **id баг-репорта** | `B-7`, `B-8`… (`B-1…B-6` заняты — это находки прогона newman) |
| **Комментарий** | Почему `Заблокирован`; или имя автотеста, если он подтверждает шаг |

## 5. Про SSO — важное

`AUTH-13` и `SSO-02…08` **не пройти без доступа к `oauth.tpu.ru`**. Это 7 кейсов.

Не оставляй их «Не начат» — ставь **`Заблокирован`** с комментарием «нет доступа к стенду ТПУ / приложение не зарегистрировано». Тогда в отчёте видно: это не мы не проверили, а нам не дали.

## 6. Когда закончишь

Скажи, и я:
1. Перенесу результаты из `OKO_ManualRun.xlsx` в итоговый `OKO_TestSummary_v1.xlsx` (там автотесты + ручные)
2. Соберу баг-репорты `B-7…` в лист «Баг-репорты» по стандарту пособия
3. Пересчитаю дашборд: Pass Rate, покрытие, критические

## 7. Если что-то непонятно в кейсе

Пиши номер — `RATE-15`, `SEC-05` — разберу, что именно надо сделать и какой ответ считать правильным. В некоторых кейсах шаги написаны для API через curl, а не для браузера — тоже скажи, перепишу под то, как тебе удобнее проходить.
