# Локальный запуск ОКО

Выберите **один** способ. Для разработки удобен Vite; для проверки собранной панели за nginx — Compose. Предпосылки: Java 21 для запуска backend вне Docker, Node.js 22 для frontend, Docker с Compose v2. Команды ниже рассчитаны на Bash.

## Вариант A: PostgreSQL + backend + Vite

Из корня репозитория, терминал 1:

```bash
docker run -d --name oko-pg -e POSTGRES_DB=oko -e POSTGRES_USER=oko \
  -e POSTGRES_PASSWORD=oko -p 127.0.0.1:5432:5432 postgres:17-alpine
cd backend
export OKO_PUBLIC_ORIGIN=http://localhost:5173
./mvnw spring-boot:run -Dspring-boot.run.profiles=dev
```

Терминал 2, из корня репозитория:

```bash
cd frontend
npm ci
npm run dev:backend
```

Откройте `http://localhost:5173`. При ненастроенном SSO доступен локальный вход-заглушка; для входа админа используйте `admin`, если список `OKO_ADMIN_LOGINS` не переопределён. Для теста виджета используйте [инструкцию для тестовых страниц](../frontend/development-guide.md).

## Вариант B: всё за локальным nginx

```bash
(cd frontend && npm ci && npm run build:deploy)
cd deploy
cp .env.example .env
```

В `.env` задайте `OKO_PROFILE=dev`, `OKO_HTTP_PORT=8080`, `OKO_PUBLIC_ORIGIN=http://localhost:8080`, `OKO_STATIC_DIR=../frontend/dist-deploy`, `OKO_ADMIN_LOGINS=admin`. Заполните `OKO_DB_PASSWORD` и `OKO_RATER_HMAC_SECRET` локальными значениями; `.env` не коммитьте. Для тестов парольного входа дополнительно задайте `OKO_ADMIN_LOGIN` и `OKO_ADMIN_PASSWORD` (не менее 16 символов), для приёма push — `OKO_MONITORING_EVENT_TOKEN`.

```bash
docker compose up -d --build
docker compose ps
```

Откройте `http://localhost:8080` и проверьте саму панель: здоровый backend не доказывает, что nginx видит статику. Остановка: `docker compose down` из `deploy/` либо остановка Vite и Maven в своих терминалах и `docker stop oko-pg` для варианта A. Не удаляйте чужие контейнеры или том БД ради обычной остановки.
