# smoke.sh — быстрая проверка стенда

Прогонять после каждого деплоя и перед демо. ~30 секунд, нужны только `bash` и `curl`.

```bash
BASE_URL=https://oko.example.org \
PUBLIC_KEY=pk_... SECRET_KEY=sk_... PUBLIC_ORIGIN=https://oko.example.org \
EVENT_TOKEN=... MONITORING_REF=qa-smoke \
bash tests/smoke/smoke.sh
```

Локально напрямую в backend (без nginx): `DIRECT=1 BASE_URL=http://localhost:8080 …`.
Windows — Git Bash или WSL.

## Что проверяется

| Блок | Проверки |
|---|---|
| Доступность и защита служебного | `/actuator/health` закрыт снаружи (404), `dev-login` → 404, `/v3/api-docs` закрыт, `/auth/me` → 401, панель отдаётся |
| Виджет: статика | `loader.js` 200, вес ≤ 10 КБ gzip, `nosniff` |
| Ключи и приём оценок | неверный ключ → 401, оценка → 201, дубль → 409, score 6 → 400, тело > 16 КБ → 400 |
| Виджет: публичные | `config` 200 + `no-store`, `frame` 200 + `frame-ancestors`, плохой ключ → 403, чужой Origin → 403 |
| Мониторинг (push) | без токена → 401, событие UP → 202, повтор → 200 duplicate |

## Что делать при падении

1. `dev-login` открылся — **немедленно** остановить и проверить профиль: это sev-1, любой войдёт админом.
2. `frame` без `frame-ancestors` — тоже sev-1: виджет можно встроить с любого сайта.
3. `503` от nginx на `/api/*` — backend не поднялся, смотреть `docker compose logs backend`.
4. Остальные падения — строка в отчёте, дефект по `docs/tests/bug-template.md`.

Скрипт ничего не печатает из секретов: значения берутся из переменных окружения и в вывод не попадают.
