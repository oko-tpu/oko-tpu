# Документация ОКО ТПУ

Начните с [обзора проекта](core/project-overview.md). Для чистого клона используйте [гайд локального запуска](deploy/local-setup.md), для первого подключения продукта — [гайд интеграции виджета](frontend/widget-integration.md).

| Раздел | Что в нём |
|---|---|
| `core/` | [Обзор проекта](core/project-overview.md), [архитектура](core/architecture.md), [требования и решения команды](core/team-reference.md). Исходные требования и протоколы — справочные материалы, а не описание текущего API. |
| `frontend/` | [Разработка панели и виджета](frontend/development-guide.md), [подключение виджета](frontend/widget-integration.md), [макеты](frontend/design-mockups.md). |
| `backend/` | [Модель данных](backend/database.md), [push-мониторинг](backend/monitoring-integration.md), [интеграция с SSO](backend/tpu-sso-backend-guide.md) и [справочник внешнего SSO](backend/tpu-sso-reference.md). |
| `deploy/` | [Локальный запуск](deploy/local-setup.md), [развёртывание и эксплуатация](deploy/deployment-guide.md), [настройка SSO](deploy/tpu-sso-setup.md), [автообновление VPS](deploy/vps-auto-update.md). |
| `tests/` | [Карта тестирования](tests/testing-guide.md), [каталог кейсов](tests/test-cases.md), [критический путь и отчёт Newman](tests/critical-path.md), [демо-чек-лист](tests/demo-checklist.md), отчёты и шаблоны. |

Исполняемые тесты, коллекции и сырые отчёты находятся в `tests/`. Машиночитаемые контракты остаются в `contracts/`: [API ОКО](../contracts/oko-openapi.yaml) и [SSO ТПУ](../contracts/tpu-sso-openapi.yaml). Правила для агентов — в корневом [AGENTS.md](../AGENTS.md).
