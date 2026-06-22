# Lotty A/B Platform

Backend-платформа для управления A/B-экспериментами: feature flags, выдача вариантов, сбор событий, отчёты, guardrails, уведомления и библиотека знаний.

**Стек:** Spring Boot 3.3, Java 21 (Virtual Threads), PostgreSQL 16, Redis 7, Liquibase, MapStruct, Lombok, Micrometer/Prometheus.

## Быстрый старт

1. **Запуск:**
   ```bash
   docker compose up -d --build
   ```
2. **Проверка готовности:** (`/ready` ответит 200 через ~60-90 сек)
   ```bash
   curl http://localhost/ready
   ```
3. **Инициализация данных:**
   Импортируйте Postman-коллекцию и окружение из папки `docs/postman/` и запускайте запросы из папок **0..7 (Setup)**. Это создаст пользователей, флаги, метрики и тестовые эксперименты.

4. **Документация:**
   [Swagger UI](http://localhost/swagger-ui/index.html).

## Документация

| Документ | Описание |
|---|---|
| [docs/RUNBOOK.md](docs/RUNBOOK.md) | Инструкция запуска, проверки, переменные окружения |
| [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) | C4 диаграммы (Context/Container/Component), ключевые решения, карта репозитория |
| [docs/TESTING.md](docs/TESTING.md) | Отчёт по тестированию: 926 тестов, 100% pass |
| [docs/OBSERVABILITY.md](docs/OBSERVABILITY.md) | Health/Ready probes, структурированные логи, Prometheus-метрики, retention |
| [docs/COMPLIANCE_MATRIX.md](docs/COMPLIANCE_MATRIX.md) | Матрица соответствия задание-критерий-реализация (B1-B10 + FX) |

## Демонстрация через Postman

Для проверки системы рекомендуется использовать Postman. Это обеспечивает:
- **Визуализацию:** Вы видите каждый запрос и форматированный JSON-ответ.
- **Автоматизацию:** Тестовые скрипты внутри коллекции сами сохраняют токены и ID созданных сущностей.
- **Полноту:** В коллекции более 100 запросов, покрывающих все блоки ТЗ (B1-C9).

**Как начать:**
1. Импортируйте `docs/postman/postman-collection.json`.
2. Импортируйте `docs/postman/postman-environment.json`.
3. Выберите окружение `Halcyon Dev`.
4. Выполните папки **0. Auth** и **1-7 Setup** по порядку.

## API Overview

| Модуль | Эндпоинты | Авторизация |
|---|---|---|
| **Auth** | `POST /auth/login`, `/refresh`, `/logout` | Public (login/refresh) |
| **Users** | `POST/GET/PUT/DELETE /users` | ADMIN |
| **Flags** | `POST/GET/PATCH /flags` | ADMIN, EXPERIMENTER |
| **Experiments** | `POST/GET/PATCH/DELETE /experiments`, lifecycle actions | ADMIN, EXPERIMENTER (write), All authenticated (read) |
| **Approver Groups** | `PUT/GET/DELETE /approver-groups` | ADMIN (write), All authenticated (read) |
| **Decide** | `POST /decide` | **Public** (SDK) |
| **Events** | `POST /events` | **Public** (SDK) |
| **Event Types** | `POST/GET/PATCH /event-types` | ADMIN |
| **Metrics** | `POST/GET/PATCH /metrics` | ADMIN |
| **Reports** | `GET /experiments/{id}/report` | All authenticated |
| **Shared Reports** | `GET /report/shared/{token}` | **Public** |
| **Insights** | `/insights/data-quality`, `/insights/segments`, `/report/export`, `/report/share` | All authenticated |
| **Notifications** | `/notification-channels`, `/notification-rules`, `/notifications/history` | ADMIN (manage), All (history) |
| **Learnings** | `/experiments/{id}/learning`, `/learnings`, `/similar-learnings` | ADMIN, EXPERIMENTER (write), All (read) |
| **Health** | `GET /health`, `GET /ready` | Public |
| **Metrics (Prometheus)** | `GET /actuator/prometheus` | **Public** |

## Допфичи (Part C)

1. **Notification Platform (C7)** — уведомления о lifecycle/guardrails через Telegram/Slack/Email (стабы), с dedup, rate limiting, configurable rules
2. **Learnings Library (C9)** — база знаний по экспериментам, поиск похожих, аудит изменений
3. **Experiment Insights (C8)** — data quality dashboard (rejection/duplicate rate, attribution completeness, traffic skew, delivery latency), сегментация метрик по атрибутам событий, CSV-экспорт отчётов, публичные ссылки на отчёты
4. **Domain Conflict & Priority (C11)** — разрешение конфликтов между экспериментами в одной зоне продукта через систему доменов, приоритетов и ставок (bids)

## Тестирование

```bash
./gradlew spotlessApply && ./gradlew build
# 926 тестов, 0 ошибок
# JaCoCo: 93% instructions, 84% branches
# Отчёт: build/reports/jacoco/html/index.html
```

## Технические требования

Технические ограничения окружения где будет выполняться сборка и запуск решения

| Параметр | Лимит |
|----------|-------|
| Время старта | < 180 секунд до готовности /ready |
| Память | < 8 GB |
| CPU | 4 ядра |
| Размер Docker-образа | < 4 GB |
| Сеть | Нет доступа в интернет при запуске и проверке | 

Технические требования к решению:

* Приложение должно запускаться командой `docker compose up -d` в корне репозитория.
* Приложение слушает только порт `80`, все сервисы общаются между собой через docker-сеть (локально).

## Использование ИИ

ИИ использовался как интеллектуальный помощник на ключевых этапах разработки:
*   **Проектирование:** Проработка архитектурных идей и подходов к реализации сложных механизмов (разрешение конфликтов, ретроактивная атрибуция).
*   **Документация:** Генерация и структурирование технических описаний и полных API-справочников.
*   **Тестирование:** Разработка сценариев и генерация фрагментов кода для Unit и E2E тестов.

Финальная сборка, код-ревью и адаптация всех материалов выполнены вручную.
