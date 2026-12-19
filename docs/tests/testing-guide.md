# Тестирование и приёмка

Зона Николая. Здесь то, что проверяет систему целиком и снаружи.
Юнит- и интеграционные тесты backend — `backend/src/test/` (зона Данила, 103 `@Test` + 4 параметризованных → 137 прогонов),
тесты панели — `frontend/src/lib/*.test.ts` (11 unit-кейсов, 19 прогонов из-за `it.each`),
e2e виджета — `frontend/scripts/widget-e2e.mjs` (`npm run test:widget`, 24 проверки).

## Карта

| Что | Где | Как запускать |
|---|---|---|
| План тестирования | `docs/tests/test-plan.md` | — |
| Каталог тест-кейсов (188) | `docs/tests/test-cases.md`, `docs/tests/test-cases.csv` (Excel/Sheets, разделитель `;`, UTF-8 BOM) | вести статусы в CSV |
| Матрица трассировки ТЗ | `docs/tests/traceability.md` | — |
| Риски и подозрения по коду | `docs/tests/risks-to-verify.md` | проверить, подтверждённое → issue |
| Сверка с репой мониторинга | `docs/tests/monitoring-vs-upstream.md` | что совпало в push-контракте и где расхождения |
| Разбор прогона автотестов 14.11.2026 | `docs/tests/autotests-run-2026-11-14.md` | что зелёный прогон доказывает, а что нет |
| Разбор свежего прогона 12.12.2026 | `docs/tests/autotests-run-2026-12-12.md` | +SSO-тест, +стенд compose, +контрактная валидация; ловушка с контрактом 0.2.0 |
| Разбор прогона Postman/newman 12.12.2026 | `docs/tests/postman-run-2026-12-12.md` | 183 запроса / 436 проверок, 4 реальных дефекта, 30 из 40 операций |
| Шаблоны | `docs/tests/bug-template.md`, `docs/tests/test-report-template.md` | — |
| Postman-коллекция | `tests/postman/OKO.postman_collection.json` + окружения `local` / `stand` | Postman Runner или `newman` (ниже) |
| Smoke стенда | `tests/smoke/smoke.sh` | `bash tests/smoke/smoke.sh` (переменные — в шапке, описание — `docs/tests/smoke-tests.md`) |
| Генератор каталога | `tests/tools/gen-test-cases.py` + `test_cases_data.py` | `python3 tests/tools/gen-test-cases.py` |

## Таблицы для защиты и ручного прогона

- [Сводная таблица по образцу заказчика](test-summary.xlsx): 188 кейсов, отдельный лист с дефектами. Статусы относятся к зафиксированным прогонам, а не к новой приёмке стенда.
- Рабочий лист ручного прогона (в процессе): 108 кейсов; порядок — в [инструкции](manual-run-howto.md).
- [API-прогон критического пути](critical-path.md) и [план тестирования](test-plan.md).
- [Чек-лист демо](demo-checklist.md): первая интеграция — push; пакетная загрузка и жизненный цикл реестра не входят в обязательный прогон.

## Как устроен каталог

`tests/tools/test_cases_data.py` — единственный источник правды по кейсам. Из него генерируются
`docs/tests/test-cases.md` и `docs/tests/test-cases.csv`, поэтому они не расходятся. Правим данные → запускаем скрипт.

Каждый кейс: **предусловия → данные → нумерованные шаги (ожидание после каждого) → постусловия → трассировка**.
Эталон формата — раздел AUTH и блок SSO.

Правила, которые соблюдаются при ревью:
- один кейс — одна проверка с одним бинарным результатом;
- все шаги пронумерованы, у каждого шага есть ожидание;
- ожидание ссылается на контракт, `docs/` или конкретный автотест;
- кейс-задача («проверить, не залипает ли») живёт в `docs/tests/risks-to-verify.md`, а не в каталоге;
- приёмочные сценарии ТЗ — в `docs/tests/traceability.md`, а не дублями в каталоге.

## newman (Postman из командной строки)

```bash
npm i -g newman
newman run tests/postman/OKO.postman_collection.json \
  -e tests/postman/OKO.local.postman_environment.json \
  --env-var adminPassword="$OKO_ADMIN_PASSWORD" --env-var eventToken="$OKO_MONITORING_EVENT_TOKEN" \
  --reporters cli,junit --reporter-junit-export tests/postman/newman-report.xml
```

Секреты не хранятся в файлах окружений: передаются через `--env-var` или вводятся в Postman
(`CHANGE-ME…` — заглушки). Отчёт `newman-report.xml` в git не кладём.

Backend для прогона: профиль `dev` с `OKO_ADMIN_LOGIN=qa-admin`, `OKO_ADMIN_PASSWORD` (≥ 16 символов),
`OKO_MONITORING_EVENT_TOKEN`, `OKO_PUBLIC_ORIGIN=http://localhost:5173`; подробности — `deploy/.env.example`.

## Что уже покрыто автоматически (не дублировать руками без причины)

- Приём оценок из виджета и с сервера: ключи, Origin, paused/archived продукт, дубликат 14 дней,
  гонка, 500 символов, тело > 16 КБ, сервис чужого продукта — `RatingIntakeIT`.
- Права: владелец не видит чужой продукт (404), архивация только админом, последний владелец — `CatalogIT`.
- Сверка `rating` ↔ `rating_daily` — `RatingIntakeIT.ratingAndDailyAggregatesAlwaysReconcile`.
- Виджет при выключенном сервере, ответе 500, ответе 10 с, на трёх стеках, `frame-ancestors` — `widget-e2e`.
- Мониторинг: идемпотентность, приоритет `STATUS_CHANGED`, привязка неизвестного ресурса — `StatusEventIT`.
- Вход по паролю, CSRF, лимит попыток, returnTo — `PasswordLoginIT`, `AuthFlowIT`.

## Пробелы автоматизации (проверяем вручную — см. TEST-CASES)

1. SSO ТПУ на живом стенде и отказ SSO (Blocked до доступа к oauth.tpu.ru, О-1).
2. Отказ БД на живом стеке: остановить PostgreSQL → `503 UNAVAILABLE`, панель с «Повторить».
3. `429 RATE_LIMITED` с `Retry-After` на приёме оценок; поведение IP-лимита за прокси (**RISK-15**).
4. Тело > 16 КБ через nginx: `400 VALIDATION_ERROR` с `details[0].field="body"`, не HTML-страница 413.
5. Нагрузка 50 rps: локально подтверждено (`tests/reports/k6-50rps-local.json`), на стенде — нет.
6. Релизы и окна «до/после» — **заблокировано**: модуль не реализован (О-3).
7. E2E панели в браузере и сквозной сценарий UI-01.
8. Сценарий защиты: свежий CI, `release-bundle`, обновление VPS, демо-данные, заморозка автообновления.

## Правила

- Только выдуманные данные: логины, ФИО, email. Никаких реальных выгрузок и секретов в репозитории.
- В `contracts/`, `backend/`, `frontend/` ничего не меняем: расхождения — issue или PR с описанием
  (что меняется, зачем, ломает ли совместимость).
