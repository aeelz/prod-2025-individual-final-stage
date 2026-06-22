# Runbook: Запуск и проверка Lotty A/B Platform

## 1. Предусловия

### Обязательные зависимости

| Зависимость | Минимальная версия | Команда проверки |
|---|---|---|
| Docker Engine | 24.0+ | `docker --version` |
| Docker Compose | v2.0+ (плагин) | `docker compose version` |
| curl | любая | `curl --version` |
| jq | 1.6+ | `jq --version` |

> **Java, Gradle, PostgreSQL и Redis устанавливать не нужно.** Все зависимости упакованы внутри Docker-контейнеров. Gradle wrapper (`./gradlew`) нужен только для запуска тестов локально (см. раздел 9).

### Проверка свободных портов

Приложение занимает три порта. Убедитесь, что они свободны:

```bash
lsof -i :80 -i :5432 -i :6379
```

Ожидаемый результат при свободных портах: пустой вывод. Если порты заняты — см. раздел 10 (Troubleshooting).

---

## 2. Переменные окружения

Все переменные имеют значения по умолчанию в `docker-compose.yml`. **Для запуска ничего задавать не нужно.** Переменные можно переопределить через `.env`-файл в корне проекта или через `export` перед запуском.

### База данных (PostgreSQL 16)

| Переменная | Значение по умолчанию | Описание |
|---|---|---|
| `POSTGRES_USER` | `lotty_user` | Имя пользователя PostgreSQL. Используется и контейнером БД, и приложением. |
| `POSTGRES_PASSWORD` | `lotty_secure_pass` | Пароль пользователя PostgreSQL. |
| `POSTGRES_DB` | `lotty_db` | Имя базы данных. Создаётся автоматически при первом запуске. |
| `POSTGRES_PORT` | `5432` | Порт PostgreSQL, проброшенный на хост. Менять только при конфликте. |

### Кэш (Redis 7)

| Переменная | Значение по умолчанию | Описание |
|---|---|---|
| `REDIS_PORT` | `6379` | Порт Redis, проброшенный на хост. |

### Приложение

| Переменная | Значение по умолчанию | Описание |
|---|---|---|
| `APP_PORT` | `80` | HTTP-порт приложения на хосте. По умолчанию стандартный порт 80 — не требует указания в URL. |
| `SPRING_THREADS_VIRTUAL_ENABLED` | `true` | Включение виртуальных потоков Java 21 (Project Loom). |
| `DEBUG_MODE` | `false` | При `true` включает детальное логирование SQL и Spring Security. |

### Безопасность (JWT)

| Переменная | Значение по умолчанию | Описание                                                                                       |
|---|---|------------------------------------------------------------------------------------------------|
| `JWT_SECRET` | `jury_secret_key_for_testing_purposes_only_at_least_32_chars` | Секретный ключ для подписи JWT-токенов. |
| `JWT_ACCESS_TOKEN_TTL` | `PT15M` | Время жизни access-токена. Формат ISO-8601 Duration. По умолчанию 30 минут.                    |
| `JWT_REFRESH_TOKEN_TTL` | `P7D` | Время жизни refresh-токена. По умолчанию 7 дней.                                               |

### Администратор (bootstrap)

| Переменная | Значение по умолчанию | Описание |
|---|---|---|
| `ADMIN_FULL_NAME` | `Admin` | Полное имя администратора, создаётся автоматически при первом старте через `AdminBootstrap`. |
| `ADMIN_EMAIL` | `admin@lotty.iternal` | Email администратора. Используется для входа. |
| `ADMIN_PASSWORD` | `lotty_hard_pass_1` | Пароль администратора. |

### Приглашения пользователей

| Переменная | Значение по умолчанию | Описание |
|---|---|---|
| `INVITE_TTL` | `PT48H` | Время жизни invite-токена (ссылки-приглашения). По умолчанию 48 часов. |
| `EXPIRY_CHECK_INTERVAL` | `PT10M` | Интервал планировщика `InviteTokenScheduler` для очистки просроченных инвайтов. По умолчанию 10 минут. |

### Email (опционально, для уведомлений)

| Переменная | Значение по умолчанию | Описание |
|---|---|---|
| `MAIL_HOST` | `smtp.gmail.com` | SMTP-сервер. Не обязателен для базовой работы. |
| `MAIL_PORT` | `587` | SMTP-порт. |
| `MAIL_USERNAME` | _(пусто)_ | Email-аккаунт отправителя. |
| `MAIL_PASSWORD` | _(пусто)_ | Пароль SMTP-аккаунта. |

---

## 3. Запуск

### Шаг 1: Получить исходный код

```bash
git clone <repo_url>
cd halcyon.ruslan
```

### Шаг 2: Запустить платформу

```bash
docker compose up -d --build
```

Эта команда выполняет следующее:
1. Собирает Docker-образ приложения (`Dockerfile` в корне).
2. Запускает контейнеры `lotty-postgres`, `lotty-redis`, `lotty-platform`.
3. Postgres и Redis запустятся первыми (healthcheck гарантирует порядок через `depends_on`).
4. Приложение ожидает, пока Postgres и Redis не пройдут healthcheck, затем стартует.
5. При первом запуске Liquibase накатывает все миграции (создание таблиц, индексов).
6. `AdminBootstrap` создаёт пользователя-администратора (`admin@lotty.iternal` / `lotty_hard_pass_1`).

**Ожидаемое время до полной готовности: 60–90 секунд.**

### Наблюдение за процессом запуска

```bash
docker compose logs -f backend
```

Признак успешного запуска — строки в логах:

```
Started LottyPlatformApplication in X.XXX seconds
AdminBootstrap: Admin user ensured: admin@lotty.iternal
```

---

## 4. Проверка готовности

### 4.1 Liveness Probe — приложение живо

```bash
curl -s http://localhost/health | jq .
```

Ожидаемый ответ (`200 OK`):

```json
{
  "status": "UP",
  "app": "lotty-platform",
  "timestamp": "2026-02-24T11:52:56.387778Z",
  "components": {
    "livenessState": {
      "status": "UP"
    }
  }
}

```

### 4.2 Readiness Probe — приложение готово к трафику

```bash
curl -s http://localhost/ready | jq .
```

Ожидаемый ответ (`200 OK`). Проверяет именно те компоненты, которые нужны для обработки запросов (группа `readiness` в `application.yml`):

```json
{
  "status": "UP",
  "components": {
    "db": {
      "status": "UP",
      "details": {
        "database": "PostgreSQL",
        "validationQuery": "isValid()"
      }
    },
    "readinessState": {
      "status": "UP"
    },
    "redis": {
      "status": "UP",
      "details": {
        "version": "7.x.x"
      }
    }
  }
}
```

При `"status": "DOWN"` на каком-либо компоненте — проверьте логи соответствующего контейнера:

```bash
docker compose logs postgres
docker compose logs redis
```

### 4.3 Swagger UI (интерактивная документация API)

Открыть в браузере: **http://localhost/swagger-ui/index.html**

Здесь доступны все эндпоинты с описаниями, схемами запросов/ответов и возможностью выполнять запросы прямо из браузера.

Путь к OpenAPI JSON-схеме: **http://localhost/v3/api-docs**

### 4.4 Prometheus-метрики

```bash
curl -s http://localhost/actuator/prometheus | head -30
```

Фильтрация только платформенных метрик:

```bash
curl -s http://localhost/actuator/prometheus | grep "^halcyon"
```

Ожидаемый результат: строки вида `halcyon_decisions_total 0.0`, `halcyon_experiments_active_total 0.0` и т.д. (нули при пустой БД — это норма).

---

## 5. Получение токена авторизации

Большинство API-эндпоинтов (кроме `/decide`, `/events`, `/health`, `/ready`) требуют JWT Bearer-токен.

### Получить access-токен

```bash
TOKEN=$(curl -s -X POST http://localhost/auth/login \
  -H 'Content-Type: application/json' \
  -d '{"email":"admin@lotty.iternal","password":"lotty_hard_pass_1"}' \
  | jq -r '.accessToken')

echo "TOKEN=$TOKEN"
```

Ожидаемый ответ от `/auth/login`:

```json
{
  "accessToken": "eyJhbGciOiJIUzI1NiJ9...",
  "refreshToken": "eyJhbGciOiJIUzI1NiJ9..."
}
```

Переменная `$TOKEN` теперь содержит access-токен. Используйте её во всех последующих запросах:

```bash
-H "Authorization: Bearer $TOKEN"
```

### Обновление токена

Access-токен живёт 30 минут. Для обновления без повторного логина:

```bash
NEW_TOKEN=$(curl -s -X POST http://localhost/auth/refresh \
  -H 'Content-Type: application/json' \
  -d "{\"refreshToken\":\"$REFRESH_TOKEN\"}" \
  | jq -r '.accessToken')
```

---

## 6. Быстрая проверка Happy-Path

Последовательность шагов демонстрирует основной рабочий цикл платформы: от создания флага до получения отчёта.

### Шаг 1: Создать feature flag

```bash
curl -s -X POST http://localhost/flags \
  -H "Authorization: Bearer $TOKEN" \
  -H 'Content-Type: application/json' \
  -d '{
    "flagKey": "btn_color",
    "valueType": "STRING",
    "defaultValue": "green",
    "description": "Цвет кнопки на странице оформления заказа"
  }' | jq .
```

Ожидаемый ответ: объект флага с `id`, `flagKey: "btn_color"`, `status: "ACTIVE"`.

### Шаг 2: Запросить решение без эксперимента — получить default

```bash
curl -s -X POST http://localhost/decide \
  -H 'Content-Type: application/json' \
  -d '{
    "subjectId": "user-1",
    "flagKeys": ["btn_color"],
    "attributes": {}
  }' | jq .
```

Ожидаемый ответ:

```json
{
  "decisions": {
    "btn_color": {
      "value": "green",
      "reason": "DEFAULT",
      "decisionId": "..."
    }
  }
}
```

`reason: "DEFAULT"` означает, что активного эксперимента нет и вернулось значение по умолчанию.

### Шаг 3: Создать типы событий

```bash
# Тип "exposure" (просмотр варианта)
curl -s -X POST http://localhost/event-types \
  -H "Authorization: Bearer $TOKEN" \
  -H 'Content-Type: application/json' \
  -d '{
    "eventKey": "exposure",
    "name": "Exposure",
    "description": "Пользователь увидел вариант",
    "requiresExposure": false
  }' | jq .

# Тип "click" (клик)
curl -s -X POST http://localhost/event-types \
  -H "Authorization: Bearer $TOKEN" \
  -H 'Content-Type: application/json' \
  -d '{
    "eventKey": "click",
    "name": "Click",
    "description": "Пользователь нажал кнопку",
    "requiresExposure": true
  }' | jq .
```

### Шаг 4: Создать метрику

```bash
curl -s -X POST http://localhost/metrics \
  -H "Authorization: Bearer $TOKEN" \
  -H "Content-Type: application/json" \
  -d '{
    "metricKey": "click_rate",
    "name": "Click Rate",
    "description": "Клики / Показы",
    "aggregation": {
      "type": "ratio",
      "numerator_event": "click",
      "denominator_event": "exposure"
    },
    "requiresExposure": true
  }' | jq .
```

### Шаг 5: Создать эксперимент (DRAFT)

```bash
EXP_ID=$(curl -s -X POST http://localhost/experiments \
  -H "Authorization: Bearer $TOKEN" \
  -H 'Content-Type: application/json' \
  -d '{
    "name": "Button Color A/B Test",
    "description": "Тестируем синюю vs красную кнопку",
    "flagKey": "btn_color",
    "trafficPercentage": 1.0,
    "variants": [
      {"variantKey": "blue", "value": "blue", "weight": 0.5, "isControl": true},
      {"variantKey": "red",  "value": "red",  "weight": 0.5, "isControl": false}
    ],
    "metrics": [
      {"metricKey": "click_rate", "isPrimary": true}
    ]
  }' | jq -r '.id')

echo "EXP_ID=$EXP_ID"
```

### Шаг 6. Создание пользователя с ролью APPROVER

```bash
# 1. Администратор создает нового пользователя и получает inviteToken
BOB_INVITE_TOKEN=$(curl -s -X POST http://localhost/users \
  -H "Authorization: Bearer $TOKEN" \
  -H 'Content-Type: application/json' \
  -d '{
    "email": "bob@lotty.local",
    "fullName": "Bob Approver",
    "role": "APPROVER"
  }' | jq -r '.inviteToken')

echo "BOB_INVITE_TOKEN=$BOB_INVITE_TOKEN"

# 2. Аппрувер принимает приглашение, задает свой пароль и сразу получает accessToken
APPROVER_TOKEN=$(curl -s -X POST http://localhost/invites/accept \
  -H 'Content-Type: application/json' \
  -d "{
    \"inviteToken\": \"$BOB_INVITE_TOKEN\",
    \"password\": \"bobpass123\"
  }" | jq -r '.accessToken')

echo "APPROVER_TOKEN=$APPROVER_TOKEN"
```

### Шаг 7: Провести эксперимент через lifecycle

```bash
# Отправить на ревью (DRAFT → IN_REVIEW)
curl -s -X POST "http://localhost/experiments/$EXP_ID/submit-review" \
  -H "Authorization: Bearer $TOKEN" | jq .status

# Одобрить (IN_REVIEW → APPROVED) — нужна роль APPROVER или ADMIN
curl -s -X POST "http://localhost/experiments/$EXP_ID/review" \
  -H "Authorization: Bearer $APPROVER_TOKEN" \
  -H 'Content-Type: application/json' \
  -d '{"decision": "APPROVED", "comment": "Выглядит хорошо"}' | jq .status

# Запустить (APPROVED → RUNNING)
curl -s -X POST "http://localhost/experiments/$EXP_ID/start" \
  -H "Authorization: Bearer $TOKEN" | jq .status
```

### Шаг 8: Запросить решение при активном эксперименте — получить вариант

```bash
curl -s -X POST http://localhost/decide \
  -H 'Content-Type: application/json' \
  -d '{
    "subjectId": "user-1",
    "flagKeys": ["btn_color"],
    "attributes": {}
  }' | jq .
```

Ожидаемый ответ:

```json
{
  "decisions": {
    "btn_color": {
      "value": "blue",
      "reason": "EXPERIMENT",
      "decisionId": "550e8400-e29b-41d4-a716-446655440000",
      "variantKey": "blue",
      "experimentId": "..."
    }
  }
}
```

`reason: "EXPERIMENT"` означает, что пользователь попал в эксперимент. `decisionId` нужен для привязки событий.

### Шаг 9: Сохранить переменные из предыдущего шага

```bash
DECISION_ID=$(curl -s -X POST http://localhost/decide \
  -H 'Content-Type: application/json' \
  -d '{"subjectId":"user-1","flagKeys":["btn_color"],"attributes":{}}' \
  | jq -r '.decisions.btn_color.decisionId')
```

### Шаг 10: Отправить события

```bash
curl -s -X POST http://localhost/events \
  -H 'Content-Type: application/json' \
  -d "{
    \"events\": [
      {
        \"eventId\": \"$(uuidgen | tr '[:upper:]' '[:lower:]')\",
        \"eventTypeKey\": \"exposure\",
        \"subjectId\": \"user-1\",
        \"decisionId\": \"$DECISION_ID\",
        \"timestamp\": \"$(date -u +%Y-%m-%dT%H:%M:%SZ)\"
      },
      {
        \"eventId\": \"$(uuidgen | tr '[:upper:]' '[:lower:]')\",
        \"eventTypeKey\": \"click\",
        \"subjectId\": \"user-1\",
        \"decisionId\": \"$DECISION_ID\",
        \"timestamp\": \"$(date -u +%Y-%m-%dT%H:%M:%SZ)\"
      }
    ]
  }" | jq .
```

Ожидаемый ответ:

```json
{
  "accepted": 2,
  "duplicates": 0,
  "rejected": 0
}
```

### Шаг 11: Завершить эксперимент и получить отчёт

```bash
# Завершить (RUNNING → COMPLETED)
curl -s -X POST "http://localhost/experiments/$EXP_ID/complete" \
  -H "Authorization: Bearer $TOKEN" \
  -H 'Content-Type: application/json' \
  -d '{"outcome": "INCONCLUSIVE", "comment": "Quick test run"}' | jq .status

# Получить отчёт
curl -s "http://localhost/experiments/$EXP_ID/report?from=2026-01-01T00:00:00Z&to=2026-12-31T23:59:59Z" \
  -H "Authorization: Bearer $TOKEN" | jq .
```

Отчёт содержит разбивку по вариантам с рассчитанными метриками.

### Шаг 12: Insights — качество данных, сегментация, экспорт

```bash
# Data quality dashboard
curl -s "http://localhost/experiments/$EXP_ID/insights/data-quality" \
  -H "Authorization: Bearer $TOKEN" | jq .
```

Ожидаемый ответ — JSON с метриками качества данных:

```json
{
  "totalEvents": 2,
  "acceptedEvents": 2,
  "rejectedEvents": 0,
  "duplicateEvents": 0,
  "rejectionRate": 0.000000,
  "duplicateRate": 0.000000,
  "attributionCompleteness": 1.000000,
  "avgDeliveryLatencyMs": 345.1205000000000000,
  "p95DeliveryLatencyMs": 348.23224999999996,
  "topRejectionReasons": [],
  "trafficSkew": [
    {
      "variantId": "bfbcea3a-0e07-4744-ac5f-ff70d7d67094",
      "variantKey": "blue",
      "expectedPercent": 50.00,
      "actualPercent": 0.00,
      "skewPercent": 50.00,
      "control": true
    },
    {
      "variantId": "ffbece73-9ff4-443d-b4d7-5e86822f0081",
      "variantKey": "red",
      "expectedPercent": 50.00,
      "actualPercent": 100.00,
      "skewPercent": 50.00,
      "control": false
    }
  ]
}

```

```bash
# Обнаружение доступных ключей сегментации
curl -s "http://localhost/experiments/$EXP_ID/insights/segments/keys" \
  -H "Authorization: Bearer $TOKEN" | jq .
# → ["country", "platform", "version"]

# Сегментированный отчёт по стране
curl -s "http://localhost/experiments/$EXP_ID/insights/segments?key=country&from=2026-01-01T00:00:00Z&to=2026-12-31T23:59:59Z" \
  -H "Authorization: Bearer $TOKEN" | jq .

# CSV-экспорт отчёта
curl -s "http://localhost/experiments/$EXP_ID/report/export?from=2026-01-01T00:00:00Z&to=2026-12-31T23:59:59Z" \
  -H "Authorization: Bearer $TOKEN" -o report.csv
cat report.csv
# → variant_key,is_control,metric_key,value
#    blue,true,click_rate,0.234000
#    red,false,click_rate,0.312000
```

---

## 7. Инициализация демонстрационных данных

Для полной демонстрации возможностей платформы рекомендуется использовать Postman-коллекцию. Это позволяет наглядно увидеть каждый этап: от создания пользователей до получения сегментированных отчетов.

**Порядок действий:**
1. Установите [Postman](https://www.postman.com/downloads/).
2. Импортируйте файлы из папки `docs/postman/`:
   - `postman-collection.json` (коллекция запросов)
   - `postman-environment.json` (окружение с переменными)
3. Выберите в правом верхнем углу окружение **Halcyon Dev**.
4. Последовательно выполняйте запросы из папок **0. Auth** и **1-7 Setup**. 
   - Скрипты внутри Postman автоматически сохраняют полученные токены и ID созданных сущностей в переменные окружения.
   - Это создаст: 3 пользователей, 5 флагов, 4 типа событий, 3 метрики и 4 тестовых эксперимента в разных статусах.

**Преимущества перед скриптами:**
- **Визуальность:** вы видите структуру JSON-запросов и ответов.
- **Интерактивность:** можно менять параметры "на лету" для проверки edge-case.
- **Полнота:** в коллекции более 100 запросов, включая проверку доменных конфликтов, guardrails и библиотеки знаний.

---

## 8. Остановка

### Остановить контейнеры (данные сохраняются)

```bash
docker compose down
```

Контейнеры останавливаются, но Docker volumes (`postgres_data`, `redis_data`) сохраняются. При следующем `docker compose up` данные будут восстановлены.

### Остановить и удалить все данные

```bash
docker compose down -v
```

Флаг `-v` удаляет volumes. База данных полностью очищается. При следующем запуске Liquibase накатит миграции заново, а `AdminBootstrap` создаст администратора с нуля.

### Остановить и пересобрать образ

```bash
docker compose down
docker compose up -d --build
```

Используйте при изменении кода приложения.

---

## 9. Запуск тестов

### Требования для локального запуска тестов

| Зависимость | Версия | Примечание |
|---|---|---|
| Java | 21 | Только для тестов. В Docker не нужна. |
| Docker | 24+ | E2E-тесты используют Testcontainers. |

Gradle wrapper (`./gradlew`) уже включён в репозиторий — устанавливать Gradle отдельно не нужно.

### Команды

```bash
# Полная сборка: форматирование + компиляция + все тесты + JaCoCo отчёт
./gradlew spotlessApply && ./gradlew build

# Только тесты (без повторного форматирования)
./gradlew test

# Только один тестовый класс
./gradlew test --tests "com.halcyon.platform.experiment.e2e.ExperimentLifecycleE2eTest"

# Только тесты одного пакета
./gradlew test --tests "com.halcyon.platform.decide.*"

# Генерация JaCoCo-отчёта (автоматически при build, но можно вызвать отдельно)
./gradlew jacocoTestReport

# Просмотр отчёта в браузере (macOS)
open build/reports/jacoco/html/index.html
```

### Ожидаемый результат

```
BUILD SUCCESSFUL in Xs
944 tests, 944 passed, 0 failed, 0 skipped
JaCoCo: 93% instructions / 84% branches
```

### Примечание о Testcontainers

E2E-тесты автоматически запускают `PostgreSQLContainer` через Testcontainers. Docker должен быть запущен на хосте. Redis в тестах отключён (mock-заглушка). При первом запуске Testcontainers скачивает образ `postgres:16-alpine` — это занимает дополнительное время.

---

## 10. Troubleshooting

| Проблема | Симптом | Решение |
|---|---|---|
| Конфликт порта 80 | `Error: address already in use` при `docker compose up` | Найти процесс: `lsof -i :80 \| grep LISTEN`. Остановить или изменить `APP_PORT=8080` в `.env`. |
| Конфликт порта 5432 | Postgres не стартует | `lsof -i :5432 \| grep LISTEN`. Остановить локальный PostgreSQL: `brew services stop postgresql` (macOS) или `sudo systemctl stop postgresql` (Linux). |
| Конфликт порта 6379 | Redis не стартует | `lsof -i :6379 \| grep LISTEN`. Остановить локальный Redis: `brew services stop redis` (macOS). |
| База данных не готова | Backend падает сразу после старта с `Connection refused` | Docker healthcheck должен решить это автоматически. Если нет — `docker compose restart backend`. |
| OOM в контейнере | Контейнер перезапускается с `exit code 137` | Увеличить лимит памяти Docker Desktop до 4 GB: Settings → Resources → Memory. |
| Spotless-ошибка при сборке | `./gradlew build` завершается с `spotlessCheck FAILED` | Запустить `./gradlew spotlessApply`, затем повторить сборку. |
| Токен истёк | API отвечает `401 Unauthorized` | Повторно выполнить команду из раздела 5 для получения нового токена. |
| E2E-тесты не запускаются | `Could not connect to Docker` | Убедиться, что Docker Desktop запущен. `docker info` не должен выдавать ошибку. |
| Testcontainers DNS-ошибка (macOS) | `java.net.UnknownHostException: ...` в E2E-тестах | Отключить VPN или прокси. Это известная проблема Testcontainers с некоторыми конфигурациями сети на macOS. |
| `AdminBootstrap` не создал пользователя | `401` при логине `admin@lotty.iternal` | Проверить логи: `docker compose logs backend \| grep AdminBootstrap`. Убедиться, что `ADMIN_EMAIL`/`ADMIN_PASSWORD` не переопределены. |
| Liquibase-ошибка при старте | `LockException` или `Checksum mismatch` | `docker compose down -v && docker compose up -d --build` — полная пересборка с чистой БД. |

---

## 11. Полезные команды

### Управление контейнерами

| Действие | Команда |
|---|---|
| Просмотр логов backend (follow) | `docker compose logs -f backend` |
| Просмотр логов postgres | `docker compose logs -f postgres` |
| Просмотр логов redis | `docker compose logs -f redis` |
| Статус контейнеров | `docker compose ps` |
| Перезапустить только backend | `docker compose restart backend` |
| Пересобрать и перезапустить backend | `docker compose up -d --build backend` |
| Войти в контейнер backend (shell) | `docker exec -it lotty-platform sh` |
| Войти в PostgreSQL | `docker exec -it lotty-postgres psql -U lotty_user -d lotty_db` |
| Войти в Redis CLI | `docker exec -it lotty-redis redis-cli` |

### API

| Действие | Команда |
|---|---|
| Получить список экспериментов | `curl -s http://localhost/experiments -H "Authorization: Bearer $TOKEN" \| jq .` |
| Получить список флагов | `curl -s http://localhost/flags -H "Authorization: Bearer $TOKEN" \| jq .` |
| Получить метрики Prometheus | `curl -s http://localhost/actuator/prometheus \| grep halcyon` |
| Список всех actuator-эндпоинтов | `curl -s http://localhost/actuator \| jq .` |

### Разработка

| Действие | Команда |
|---|---|
| Форматирование кода (Spotless) | `./gradlew spotlessApply` |
| Проверка форматирования (CI) | `./gradlew spotlessCheck` |
| Запуск всех тестов | `./gradlew test` |
| Генерация JaCoCo-отчёта | `./gradlew jacocoTestReport` |
| Открыть JaCoCo-отчёт (macOS) | `open build/reports/jacoco/html/index.html` |
| Запустить конкретный тест | `./gradlew test --tests "com.halcyon.platform.decide.service.DecisionServiceTest"` |
| Полная пересборка | `./gradlew clean build` |
