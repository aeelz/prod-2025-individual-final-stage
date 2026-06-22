# Архитектура Halcyon A/B Platform

## 1. C4 Context (L1) — Контекст системы

![c4-context](images/c4-context.png)

**Ключевые акторы:**

| Актор | Роль | Доступ |
|---|---|---|
| **Product App (SDK)** | Клиентское приложение: запрашивает вариант флага и отправляет события | `POST /decide`, `POST /events` — **без авторизации** |
| **Admin** | Управляет пользователями, каталогами, уведомлениями | Все эндпоинты |
| **Experimenter** | Создаёт флаги, эксперименты, learnings | Флаги, эксперименты (свои), learnings |
| **Approver** | Одобряет/отклоняет эксперименты | Только review-эндпоинты |
| **Viewer** | Читает отчёты и историю | GET-эндпоинты отчётности |

---

## 2. C4 Container (L2) — Контейнеры

![c4-container](images/c4-container.png)

**Ответственности контейнеров:**

| Контейнер | Технология | Назначение | Ограничения                                           |
|---|---|---|-------------------------------------------------------|
| `backend` | Spring Boot 3.3, Java 21 | Вся бизнес-логика, REST API, scheduler | Единственный процесс; нет горизонтального масштабирования |
| `postgres` | PostgreSQL 16-alpine | Персистентное хранение всех данных | changesets Liquibase; forward-only миграции           |
| `redis` | Redis 7-alpine | Кэш конфигурации `/decide` | Только кэш; не используется для сессий или очередей   |

---

## 3. C4 Component (L3) — Критичный путь: decide → event → report / guardrail

Данная диаграмма показывает взаимодействие компонентов внутри контейнера `backend` на критичном пути обработки запросов.

![c4-component](images/c4-component.png)

### Детальное описание каждого шага критичного пути

#### 3.1 POST /decide — Выдача варианта

| Шаг | Компонент | Что происходит | Ключевой момент |
|---|---|---|---|
| 1 | `DecisionConfigCache` | Загрузить конфигурацию эксперимента из Redis | Cache hit: O(1). Cache miss: запрос к PostgreSQL + запись в Redis |
| 2 | `ParticipationPolicyService` | Проверить, не превышен ли лимит активных экспериментов для субъекта | Политика глобальная: `maxActiveExperiments`, `cooldownSeconds` |
| 3 | `TargetingEngine` | Вычислить targeting DSL (JSON → AST → evaluate) | DSL парсится в AST при валидации, re-parse per request |
| 4 | `MurmurHash3` | Назначить вариант по хэшу `subjectId + experimentSalt` | Детерминизм: один субъект всегда получает один вариант |
| 5 | `DecisionRepository` | Сохранить запись в `decisions` | Если запись уже есть (же subjectId+flagKey) — upsert |
| Return | `DecisionController` | Вернуть `{ value, decisionId, experimentId, reason, variantKey }` | `reason = EXPERIMENT` или `DEFAULT` |

**Когда возвращается DEFAULT:**
- Нет активного эксперимента для flagKey
- Пользователь не проходит targeting rules
- Пользователь превышает participation policy limits
- Трафик-процент: пользователь не попал в эксперимент (`hash % 10000 > trafficPercentage * 10000`)

#### 3.2 POST /events — Приём событий (batch)

| Шаг | Компонент | Что происходит | Ключевой момент |
|---|---|---|---|
| 1 | `EventService` | Проверить eventTypeKey в каталоге EventType | Если тип не найден → rejected (не ошибка, а отклонение) |
| 2 | `EventRepository` | Проверить дедупликацию по `eventId` | Если eventId уже в БД → `duplicate`, не сохраняется |
| 3 | `EventService` | Проверить required fields из EventType.requiredFields | Если поле отсутствует → rejected |
| 4 | `DecisionRepository` | Найти Decision по `subjectId + flagKey` | Нужно для атрибуции к эксперименту |
| 5 | `EventService` | Для requireExposure=true: проверить наличие exposure | Если exposure нет → сохранить с `exposureConfirmed=false` |
| 6 | `EventRepository` | Сохранить Event | Один SQL INSERT |
| 7 | `EventService` | Ретроактивное подтверждение экспозиции | Если пришло exposure-событие → UPDATE всех pending конверсий |

**Out-of-order события (ретроактивная атрибуция):**

Проблема: клиент может прислать `click` раньше, чем `exposure`. Без обработки — конверсия не атрибутируется.

Решение: событие сохраняется немедленно с `exposureConfirmed=false`. Когда позже приходит `exposure`, вызывается `EventRepository.confirmExposureByDecisionId()`, который делает `UPDATE events SET exposure_confirmed=true WHERE decision_id=? AND event_type_key IN (requireExposure types)`.

**Структура ответа batch:**
```json
{
  "accepted": 1,
  "rejected": 0,
  "duplicates": 0,
  "details": [
    { "eventId": "...", "status": "ACCEPTED", "experimentId": "...", "variantKey": "blue" }
  ]
}
```

#### 3.3 @Scheduled Guardrail Check — Автоматическая защита

**Интервал:** `guardrail.check.interval-ms=60000` (настраивается через application.yml)

| Шаг | Что происходит | Подробности |
|---|---|---|
| 1 | Найти все RUNNING эксперименты | `ExperimentRepository.findByStatus(RUNNING)` |
| 2 | Для каждого guardrail: вычислить метрику | `MetricCalculationService` вызывает нативный SQL: `COUNT / RATIO / AVG` по `events` за `windowSeconds` |
| 3 | Сравнить с threshold | Если `currentValue > threshold` (для ratio/avg) или `< threshold` (зависит от метрики) |
| 4 | Записать `GuardrailTrigger` | Аудит: `experiment_id, metric_key, current_value, threshold, action, triggered_at` |
| 5 | Выполнить action | `PAUSE` → статус PAUSED; `ROLLBACK` → статус ROLLBACK |
| 6 | Опубликовать уведомление | `NotificationEventPublisher.publishGuardrailEvent()` |
| 7 | Сбросить кэш | `DecisionConfigCache.evictExperiment(flagKey)` |

**Важно:** Одно срабатывание — одна запись в `guardrail_triggers`. Повторная проверка не срабатывает для уже неработающего эксперимента (статус != RUNNING).

#### 3.4 GET /experiments/{id}/report — Построение отчёта

`ReportService` строит отчёт на лету (no pre-computed tables):

| Шаг | Что происходит |
|---|---|
| 1 | Загрузить эксперимент с вариантами и метриками |
| 2 | Для каждого варианта и каждой метрики: вызвать `MetricCalculationService.calculate()` |
| 3 | `MetricCalculationService` выполняет нативный SQL с фильтром по `from/to`, `variant_key`, `experiment_id` |
| 4 | Агрегации: `COUNT` (для count-метрик), `SUM(numerator)/SUM(denominator)` (для ratio), `AVG(properties->>'field')` (для avg) |
| 5 | Включить историю guardrail triggers |
| 6 | Вернуть `{ experimentId, variants: [{ variantKey, metrics: { key: value } }], guardrailTriggers }` |

**Производительность отчёта** обеспечивается индексами `idx_events_type_timestamp` и `idx_decisions_subject_flag`.

---

## 4. Ключевые архитектурные решения

### 4.1 Монолитное Spring Boot приложение

| | |
|---|---|
| **Проблема** | Нужно быстро собрать и задемонстрировать все модули системы |
| **Решение** | Единый Spring Boot монолит с чёткой пакетной структурой по доменам |
| **Обоснование** | Простота деплоя (`docker compose up`), нет network latency между сервисами, достаточно для масштаба задачи |
| **Риски** | Невозможно масштабировать отдельные компоненты (например, `/decide` под высокой нагрузкой отдельно от `/events`) |
| **Альтернативы** | Microservices: отдельные сервисы для decide, events, reports; Event-driven: Kafka/Kinesis для событий |

### 4.2 MurmurHash3 для назначения вариантов

| | |
|---|---|
| **Проблема** | Нужно распределять пользователей по вариантам детерминированно и равномерно |
| **Решение** | `MurmurHash3.hash32(subjectId + experimentSalt)` → bucket [0..9999] → вариант по весам |
| **Обоснование** | Детерминизм (один субъект → один вариант), равномерность (нет смещения), независимость от состояния (нет БД-запроса) |
| **Почему соль?** | Изменяет распределение для разных экспериментов: один пользователь не попадает в одинаковые варианты разных экспериментов. Соль генерируется при создании эксперимента. |
| **Риски** | При изменении `trafficPercentage` или весов вариантов — часть пользователей может переключиться на другой вариант (нарушение stickiness) |
| **Альтернативы** | Persistent bucket table: сохранять назначение в БД (гарантированный stickiness, но дороже) |

### 4.3 Redis-кэш для конфигурации `/decide`

| | |
|---|---|
| **Проблема** | `/decide` — самый горячий эндпоинт; каждый вызов требует конфигурацию эксперимента |
| **Решение** | `DecisionConfigCache`: кэш `flagKey → ExperimentConfig` в Redis, TTL + инвалидация при изменениях |
| **Обоснование** | Конфигурация эксперимента редко меняется; кэш снижает нагрузку на PostgreSQL на порядки |
| **Инвалидация** | При любом изменении эксперимента (старт/пауза/обновление) → `cache.evict(flagKey)` |
| **Риски** | Stale-чтение в окне между изменением и инвалидацией (< секунды при прямом изменении); при падении Redis — cache miss, деградация на прямые запросы к БД |
| **В тестах** | Redis заменён на stub (`@MockBean StringRedisTemplate`); unit-тесты не зависят от Redis |

### 4.4 Ретроактивная атрибуция (out-of-order события)

| | |
|---|---|
| **Проблема** | SDK может прислать конверсию (`click`) до экспозиции (`exposure`) — стандартная ситуация при батчевой отправке |
| **Решение** | Хранить все события; при получении exposure делать `UPDATE events SET exposure_confirmed=true WHERE ...` |
| **Обоснование** | Не требует очередей/async; события хранятся с `exposureConfirmed=false` до подтверждения |
| **Ограничение** | Синхронный UPDATE; при большом объёме pending событий — нагрузка на БД при получении exposure |
| **Альтернативы** | Event streaming (Kafka): события сохраняются в очередь, consumer атрибутирует при наличии пары |

### 4.5 Targeting DSL (parser → AST → evaluator)

| | |
|---|---|
| **Проблема** | Правила таргетинга должны быть гибкими (страна, версия, платформа, любые атрибуты), но хранимыми как данные |
| **Решение** | Собственный JSON DSL: `{"op":"AND","rules":[{"field":"platform","op":"EQ","value":"ios"}]}`. Parser → AST → TargetingEvaluator |
| **Формат** | LogicalNode (AND/OR/NOT) + ComparisonNode (EQ/NEQ/GT/GTE/LT/LTE/IN/NOT_IN/CONTAINS) |
| **Валидация** | `TargetingValidator` проверяет DSL при создании/обновлении эксперимента (до старта) |
| **Риски** | Re-parse DSL per request (нет JIT-компиляции); при очень сложных вложенных правилах — линейный parsing |
| **Альтернативы** | Spring Expression Language (SpEL): мощнее, но небезопасен в multi-tenant контексте |

### 4.6 Participation Policy

| | |
|---|---|
| **Проблема** | Пользователь может постоянно участвовать в экспериментах, получая нерелевантные варианты |
| **Решение** | `ParticipationPolicy`: `maxActiveExperiments` (не более N одновременно) + `cooldownSeconds` (пауза между экспериментами) |
| **Применение** | Глобальная политика: одна на всю систему. Проверяется в `DecisionService` до назначения варианта |
| **Ограничение** | Нет per-experiment политики; все пользователи подпадают под одни правила |
| **Default** | Без установки политики — без ограничений |

### 4.7 Notification Platform — Spring ApplicationEventPublisher

| | |
|---|---|
| **Проблема** | Уведомления не должны мешать транзакции (если уведомление не отправилось, эксперимент всё равно должен измениться) |
| **Решение** | `@TransactionalEventListener(phase = AFTER_COMMIT)`: уведомление отправляется только после успешного коммита |
| **Обоснование** | Гарантия: если транзакция откатилась, уведомление не отправляется. Уведомления не блокируют бизнес-операцию. |
| **Риски** | In-process доставка: при падении процесса после коммита, но до отправки уведомления — уведомление теряется. Нет retry. |
| **Channel senders** | Реальные HTTP-отправители: `TelegramChannelSender` (Telegram Bot API via RestClient), `SlackChannelSender` (Slack Incoming Webhook via RestClient), `EmailChannelSender` (SMTP via JavaMailSender). При ошибке доставки `NotificationDispatchService` перехватывает исключение и записывает `status=FAILED`. |
| **Дедупликация** | По fingerprint = hash(eventType + experimentId + sourceType) в окне `dedupWindowSeconds` |
| **Rate limiting** | `rateLimitCount` уведомлений за `rateLimitWindowSeconds` per rule |

### 4.8 Learnings Library — сигналы похожести

| | |
|---|---|
| **Проблема** | Нужно находить похожие эксперименты при создании нового, чтобы не повторять ошибки |
| **Решение** | 5 сигналов похожести: flag key, metric key, overlapping tags (JSONB), guardrail metric keys, variant count |
| **Алгоритм** | Для каждого сигнала — отдельный DB-запрос; результаты объединяются через merge (by UUID); причина комбинируется |
| **Tags similarity** | Native SQL с `jsonb_array_elements_text` — найти learnings с пересечением тегов |
| **Guardrail similarity** | JPQL через `Guardrail` entity: найти эксперименты с теми же guardrail metric keys |
| **Variant count** | JPQL: `COUNT(Variant)` для каждого эксперимента = количество вариантов текущего |
| **Ограничения** | Не ML-based; нет семантического поиска по тексту; не учитывает аудиторию (targeting rules) |

### 4.9 DataRetentionService

| | |
|---|---|
| **Проблема** | Без очистки таблицы `decisions` и `events` растут бесконечно |
| **Решение** | `@Scheduled(cron="0 0 3 * * *")` — батчевое DELETE каждую ночь в 03:00 UTC |
| **Параметры** | `decisions`: удалять старше 90 дней. `events`: старше 180 дней. Размер батча: 10 000 строк |
| **Обоснование** | Батч предотвращает долгий эксклюзивный лок таблицы; ночное время минимизирует конкуренцию |
| **Риски** | При накоплении десятков миллионов строк — процесс может занять минуты |

### 4.10 Virtual Threads (Java 21)

| | |
|---|---|
| **Проблема** | Блокирующие I/O (JDBC, Redis) ограничивают throughput при использовании platform threads |
| **Решение** | `spring.threads.virtual.enabled=true` — Tomcat и Spring async используют virtual threads |
| **Обоснование** | Virtual threads позволяют держать тысячи одновременных блокирующих запросов при минимальном потреблении памяти |
| **Ограничения** | Требует Java 21+; не все библиотеки корректно работают с virtual threads (pinning) |

### 4.11 Liquibase для версионирования схемы

| | |
|---|---|
| **Решение** | 10 changeset-файлов SQL (001..010), применяются в порядке мастер-файла |
| **Обоснование** | Воспроизводимость: база данных приводится к точному состоянию автоматически при старте |
| **Ограничения** | Forward-only: changelog не поддерживает автоматический rollback |

---

## 5. Модель данных — ключевые сущности и связи

```
users ←─────── experiments (owner_id FK)
  ↑                  │
  │              ┌───┼───────────────────┐
  │              ↓   ↓                   ↓
  │           variants  guardrails  experiment_metrics
  │
  │           decisions (flag_key → feature_flags)
  │              │
  │              ↓
  │           events (decision_id FK)
  │
  ├── experiment_learnings (created_by, updated_by FK)
  │       │
  │       └── learning_change_log (learning_id FK, changed_by FK)
  │
  ├── notification_channels
  │       │
  │       └── notification_rules (channel_id FK)
  │               │
  │               └── notification_log (rule_id FK)
  │
  ├── invite_tokens (invited_by FK)
  └── refresh_tokens (user_id FK)

guardrail_triggers (experiment_id FK → experiments)

event_audit_log (experiment_id → experiments, ingestion audit)

participation_policies (global, no FK)
subject_participations (subject_id, experiment_id)

report_share_links (token UUID UNIQUE, experiment_id → experiments, created_by FK → users)
```

**Ключевые решения в модели:**

| Решение | Причина |
|---|---|
| `feature_flags.flag_key` — PK (String) | Human-readable ключ как первичный; проще для SDK |
| `experiments.targeting_rules` — JSONB | Гибкость DSL без изменения схемы |
| `events.properties` — JSONB (как text) | Произвольные атрибуты событий; кастинг `::jsonb` при запросах |
| `experiment_learnings.tags/links` — JSONB | Массивы строк/объектов без отдельных таблиц |
| `notification_log.fingerprint` — text (hash) | Дедупликация без хранения всей логики |

---

## 6. Карта репозитория

```
halcyon.ruslan/
├── build.gradle.kts              ← зависимости, Spotless, JaCoCo, задачи сборки
├── docker-compose.yml            ← backend + postgres + redis (порты, healthchecks, сеть)
├── Dockerfile                    ← multi-stage: gradle build → slim runtime image (eclipse-temurin:21-jre)
├── config/codestyle.xml          ← Eclipse 4.21 formatter config (используется Spotless)
│
├── docs/                         ← 📁 ДОКУМЕНТАЦИЯ СДАЧИ
│   ├── RUNBOOK.md                ← Запуск, проверка, troubleshooting
│   ├── ARCHITECTURE.md           ← C4 диаграммы, решения, карта (этот файл)
│   ├── TESTING.md                ← Отчёт тестирования, покрытие
│   ├── OBSERVABILITY.md          ← Логи, метрики, probes, индексы, кэш
│   ├── COMPLIANCE_MATRIX.md      ← Матрица соответствия B1-B10 + FX
│   ├── DEMO_GUIDE.md             ← Подробные сценарии демонстрации
│   ├── DEMO_PLAN.md              ← 30-минутный план демонстрации
│   ├── postman/                  ← Папка с Postman-коллекцией и окружением
│   └── POSTMAN_API_REFERENCE.md  ← Текстовый справочник всех запросов
│
├── src/main/java/com/halcyon/platform/
│   ├── LottyPlatformApplication.java   ← Точка входа (@EnableScheduling)
│   │
│   ├── common/                         ← 🔧 Общая инфраструктура
│   │   ├── cache/
│   │   │   └── ExperimentCacheService  ← Redis-кэш: put/get/evict
│   │   └── infrastructure/
│   │       ├── config/                 ← OpenAPI, WebConfig, RedisConfig
│   │       ├── scheduler/
│   │       │   └── DataRetentionService← @Scheduled: очистка decisions/events
│   │       └── web/
│   │           ├── ProbeController     ← GET /health, GET /ready
│   │           ├── dto/                ← ErrorResponse, HealthResponse
│   │           ├── exception/          ← ErrorCode, ConflictException, NotFoundException...
│   │           └── validation/         ← @ValidEnum аннотация + валидатор
│   │
│   ├── iam/                            ← 🔐 Identity & Access Management
│   │   ├── config/AdminBootstrap       ← Создаёт admin при первом старте
│   │   ├── controller/                 ← AuthController, UserController, InviteController
│   │   ├── domain/model/               ← User, RefreshToken, InviteToken
│   │   ├── security/                   ← JwtAuthFilter, SecurityConfig, UserPrincipal
│   │   ├── service/                    ← AuthService, UserService, InviteService
│   │   └── util/                       ← JwtUtil, HashUtil
│   │
│   ├── flag/                           ← 🚩 Feature Flags
│   │   ├── controller/                 ← FeatureFlagController (POST/GET/PATCH /flags)
│   │   ├── domain/model/               ← FeatureFlag (key PK, valueType, defaultValue)
│   │   └── service/                    ← FeatureFlagService, ValueTypeValidator
│   │
│   ├── experiment/                     ← 🧪 Experiments Management
│   │   ├── controller/                 ← ExperimentController, ApproverGroupController
│   │   ├── domain/
│   │   │   ├── model/                  ← Experiment, Variant, Guardrail, ExperimentMetric,
│   │   │   │                              ExperimentReview, ApproverGroup, GuardrailTrigger
│   │   │   └── repository/             ← JPA repos + JPQL/native queries
│   │   ├── enums/
│   │   │   └── ExperimentStatus        ← State machine: DRAFT→IN_REVIEW→APPROVED→
│   │   │                                  RUNNING↔PAUSED/ROLLBACK→COMPLETED/REJECTED/ARCHIVED
│   │   ├── mapper/                     ← ExperimentMapper (MapStruct)
│   │   └── service/
│   │       ├── ExperimentService            ← CRUD, findById
│   │       ├── ExperimentLifecycleService   ← submitForReview, review, start, pause,
│   │       │                                   rollback, resume, complete, archive, rework
│   │       ├── ExperimentValidationService  ← Валидация вариантов, метрик
│   │       ├── ApproverGroupService         ← Управление approver groups
│   │       └── GuardrailEnforcementService  ← @Scheduled проверка guardrails
│   │
│   ├── decide/                         ← ⚡ Runtime Decision Engine (ГОРЯЧИЙ ПУТЬ)
│   │   ├── controller/                 ← DecisionController (POST /decide)
│   │   │                                  ParticipationPolicyController
│   │   ├── cache/                      ← DecisionConfigCache (Redis wrapper)
│   │   │                                  FlagCacheService
│   │   ├── domain/model/               ← Decision, SubjectParticipation, ParticipationPolicy
│   │   ├── util/
│   │   │   └── MurmurHash3             ← hash32(subjectId+salt) → [0..9999]
│   │   └── service/
│   │       ├── DecisionService         ← Основная логика: load→check→eval→hash→save
│   │       └── ParticipationPolicyService← cooldown + maxActive check
│   │
│   ├── dsl/                            ← 📐 Targeting DSL
│   │   ├── model/                      ← AST: LogicalNode (AND/OR/NOT),
│   │   │                                        ComparisonNode (EQ/NEQ/GT/LT/IN...)
│   │   ├── parser/
│   │   │   ├── TargetingParser         ← JSON → AST
│   │   │   └── TargetingValidator      ← Валидация DSL при создании эксперимента
│   │   ├── evaluator/
│   │   │   ├── TargetingEvaluator      ← AST + attributes → boolean
│   │   │   └── ValueComparator         ← Сравнение типизированных значений
│   │   └── service/
│   │       └── TargetingEngine         ← Фасад: parse + evaluate
│   │
│   ├── event/                          ← 📨 Event Ingestion
│   │   ├── controller/                 ← EventController (POST /events)
│   │   │                                  EventTypeController
│   │   ├── domain/model/               ← Event, EventType
│   │   └── service/
│   │       ├── EventService            ← Batch ingestion: validate→dedup→attribute→save
│   │       └── EventTypeService        ← CRUD каталога типов событий
│   │
│   ├── metric/                         ← 📊 Metric Catalog & Calculation
│   │   ├── controller/                 ← MetricController (POST/GET/PATCH /metrics)
│   │   ├── domain/model/               ← MetricDefinition (key, name, aggregation JSONB)
│   │   └── service/
│   │       ├── MetricDefinitionService ← CRUD каталога метрик
│   │       └── MetricCalculationService← Вычисление: count/ratio/avg (native SQL)
│   │
│   ├── report/                         ← 📈 Reporting
│   │   ├── controller/                 ← ReportController (GET /experiments/{id}/report)
│   │   └── service/
│   │       └── ReportService           ← Агрегация per-variant по метрикам + guardrail history
│   │
│   ├── notification/                   ← 🔔 Notification Platform (допфича C7)
│   │   ├── channel/                    ← NotificationChannelSender (interface)
│   │   │                                  TelegramChannelSender (Telegram Bot API via RestClient)
│   │   │                                  SlackChannelSender (Slack Incoming Webhook via RestClient)
│   │   │                                  EmailChannelSender (SMTP via JavaMailSender)
│   │   │                                  ChannelSenderRegistry (by ChannelType)
│   │   ├── controller/                 ← NotificationChannelController
│   │   │                                  NotificationRuleController
│   │   │                                  NotificationLogController
│   │   ├── domain/model/               ← NotificationChannel, NotificationRule, NotificationLog
│   │   ├── dto/                        ← Request/Response DTOs
│   │   ├── enums/                      ← ChannelType, NotificationEventType, Severity,
│   │   │                                  SourceType, NotificationStatus
│   │   ├── event/
│   │   │   ├── PlatformNotificationEvent← POJO события уведомления
│   │   │   ├── NotificationEventPublisher← publishLifecycleEvent/publishGuardrailEvent
│   │   │   └── NotificationEventListener← @TransactionalEventListener(AFTER_COMMIT)
│   │   └── service/
│   │       ├── NotificationDispatchService← Ядро: правила→dedup→rate limit→render→send→log
│   │       ├── NotificationChannelService ← CRUD каналов
│   │       ├── NotificationRuleService    ← CRUD правил
│   │       ├── NotificationLogService     ← История уведомлений
│   │       └── NotificationMessageRenderer← Шаблонизатор с {{placeholder}} заменой
│   │
│   ├── insight/                         ← 🔍 Experiment Insights + Shareable Links (допфича C8)
│   │   ├── controller/                 ← InsightController
│   │   │                                  GET /{id}/insights/data-quality
│   │   │                                  GET /{id}/insights/segments/keys
│   │   │                                  GET /{id}/insights/segments?key=
│   │   │                                  GET /{id}/report/export
│   │   │                                  POST /{id}/report/share   ← создать share-ссылку
│   │   │                              SharedReportController (public)
│   │   │                                  GET /report/shared/{token} ← без авторизации
│   │   ├── domain/
│   │   │   ├── model/                  ← ReportShareLink (token, experimentId, from/to, createdBy)
│   │   │   └── repository/             ← ReportShareLinkRepository (findByToken)
│   │   ├── dto/response/               ← DataQualityResponse, SegmentedReportResponse,
│   │   │                                  ReportShareLinkResponse (token, shareUrl, ...)
│   │   └── service/
│   │       ├── DataQualityService      ← Rejection/duplicate rates, attribution,
│   │       │                              traffic skew, delivery latency (avg+p95)
│   │       ├── SegmentationService     ← Metrics by JSONB property key
│   │       │                              (country, platform, version...)
│   │       ├── ExportService           ← CSV export of report data
│   │       └── ShareableLinkService    ← createLink (UUID token) + resolveReport (→ ReportService)
│   │
│   └── learning/                       ← 📚 Learnings Library (допфича C9)
│       ├── controller/                 ← LearningController
│       │                                  POST /experiments/{id}/learning
│       │                                  PATCH /experiments/{id}/learning
│       │                                  GET /experiments/{id}/learning
│       │                                  GET /experiments/{id}/learning/history
│       │                                  GET /experiments/{id}/similar-learnings
│       │                                  GET /learnings (поиск)
│       ├── domain/model/               ← ExperimentLearning, LearningChangeLog
│       ├── dto/                        ← CreateLearningRequest, UpdateLearningRequest,
│       │                                  LearningResponse, SimilarLearningResponse,
│       │                                  LearningChangeLogResponse
│       ├── enums/                      ← LearningResult (ROLLOUT, ROLLBACK, NO_EFFECT)
│       └── service/
│           └── LearningService         ← CRUD + search (full-text + filters) +
│                                          findSimilar (5 сигналов) + changelog
│
├── src/main/resources/
│   ├── application.yml                 ← Конфигурация: DB, Redis, JWT, guardrail, learning
│   ├── logback-spring.xml              ← JSON (prod) / text (test) логирование
│   └── db/changelog/
│       ├── db.changelog-master.yaml    ← Порядок применения changesets
│       └── changeset/
│           ├── 001-iam-schema.sql      ← users, roles, refresh_tokens, invite_tokens
│           ├── 002-flag-schema.sql     ← feature_flags
│           ├── 003-experiment-schema.sql← experiments, variants, guardrails, metrics, reviews,
│           │                              approver_groups, experiment_versions, guardrail_triggers
│           ├── 004-decide-schema.sql   ← decisions, subject_participations, participation_policies
│           ├── 005-metric-schema.sql   ← metric_definitions
│           ├── 006-event-schema.sql    ← events, event_types
│           ├── 007-notification-schema.sql← notification_channels, rules, log
│           ├── 008-learnings-schema.sql← experiment_learnings, learning_change_log
│           ├── 009-insight-schema.sql  ← event_audit_log (ingestion audit trail)
│           └── 010-report-links-schema.sql← report_share_links (token UUID UNIQUE, experiment_id,
│                                           from_ts, to_ts, created_by FK users, created_at);
│                                           INDEX idx_share_links_token, idx_share_links_experiment
│
└── src/test/java/com/halcyon/platform/
    ├── BaseIntegrationTest.java        ← @SpringBootTest + Testcontainers PostgreSQLContainer
    ├── common/                         ← infrastructure, exception, health, validation tests
    ├── iam/                            ← auth, user, invite, JWT, security tests
    ├── flag/                           ← service + controller + e2e tests
    ├── experiment/                     ← service + controller + e2e lifecycle/approver tests
    ├── decide/                         ← service + controller + e2e decision/policy tests
    ├── dsl/                            ← parser, validator, evaluator, model tests
    ├── event/                          ← service + controller + e2e ingestion/types tests
    ├── metric/                         ← service + controller + e2e tests
    ├── report/                         ← controller + e2e report tests
    ├── insight/                        ← service (data quality, segmentation, export) + controller tests
    ├── notification/                   ← service (dispatch, channel, rule) + channel sender tests
    └── learning/                       ← service tests (CRUD, search, findSimilar)
```

---

## 7. Ключевые ограничения и упрощения

| Ограничение | Где проявляется | Влияние на демо |
|---|---|---|
| **Монолит** | Весь код в одном JVM-процессе | Нет горизонтального масштабирования; при перезапуске — кратковременный downtime |
| **Channel senders требуют реальных credentials** | `TelegramChannelSender` (Telegram Bot API), `SlackChannelSender` (Slack Webhook), `EmailChannelSender` (SMTP) делают реальные HTTP-запросы | При недействительных credentials — отправка падает с `status=FAILED` в `notification_log`; история уведомлений видна в `GET /notifications/history`; при корректных credentials уведомление приходит в реальный мессенджер |
| **Participation Policy — глобальная** | Одна политика для всей системы | Нет per-experiment настройки ограничений участия; все пользователи подпадают под одни правила |
| **Нет статистических тестов** | `ReportService` возвращает raw метрики | Нет p-value, confidence interval, SRM (sample ratio mismatch) детекции |
| **DataRetention — батчевый DELETE** | `@Scheduled` раз в сутки в 03:00 UTC | При накоплении миллионов строк — процесс может занять минуты; не real-time очистка |
| **Guardrail check — polling** | `@Scheduled` с интервалом 60с (настраивается) | Не real-time: задержка реакции до 60 секунд после превышения порога |
| **Redis кэш — TTL-based** | TTL в секундах + инвалидация при записи | Возможно stale-чтение в коротком окне между изменением и инвалидацией |
| **Нет frontend** | Только REST API + Swagger UI | Все сценарии через curl, Postman или Swagger; нет визуализации графиков |
| **Нет retry для уведомлений** | `@TransactionalEventListener` — single attempt | При неудачной доставке уведомление не переотправляется; `status=FAILED` сохраняется в `notification_log`; повторной попытки нет |
| **Learning similarity — не ML** | 5 сигналов по структурным данным | Нет семантического поиска по тексту гипотезы; нет поиска по targeting rules |
| **Report on demand** | Нет pre-computed aggregations | При очень большом объёме событий — отчёт может быть медленным; индексы и retention снижают риск |
| **Enforce-on-complete policy** | `learning.enforce-on-complete=true` по умолчанию; требует `isComplete=true` | Завершить эксперимент невозможно без learning-записи с `isComplete=true`; отключается через env `LEARNING_ENFORCE_ON_COMPLETE=false` |
| **Shareable report links — без срока действия** | `report_share_links.token` — постоянный UUID, не протухает | Зная токен, любой получит доступ к отчёту бессрочно; отозвать ссылку можно только через прямое удаление строки из БД |
| **Audit log растёт** | `event_audit_log` хранит запись для каждого ingestion attempt | При высоком трафике таблица может расти быстро; нет автоматической очистки (добавить через DataRetentionService при необходимости) |
| **Segmentation — по JSONB** | Сегментация работает только по ключам из `event.properties` | Нет сегментации по атрибутам субъекта (targeting attributes); при большом количестве уникальных значений — запрос может быть медленным |
| **CSV export — on-the-fly** | CSV генерируется из отчёта на лету, не кэшируется | При большом количестве метрик и вариантов — время ответа пропорционально размеру отчёта |
| **Нет отдельного поля `conflictPolicy`** | ТЗ 11.3 упоминает «политику конфликта» как атрибут эксперимента; в реализации отдельного enum-поля нет | Все три стратегии (mutual exclusion, bid-based, priority tiers) реализованы через единый алгоритм: значения `priority` и `bid` на эксперименте неявно выбирают стратегию. Не влияет на функциональность, но поле не видно в API как явный выбор «политики». |
| **`resolveRejectionReason`: пограничный кейс** | Если эксперимент с непустым `conflictDomains` вытеснен `applyCapPolicy` (лимит слотов), причина Decision может быть ошибочно `DOMAIN_CONFLICT` вместо `MAX_EXPERIMENTS` | Проявляется только когда число domain-победителей батча превышает `maxConcurrentExperiments` и вытесненный эксперимент имеет домены. Функциональный результат корректен (`lostTo=null`); неверен только `reason`-enum в записи Decision. |
| **`StickyState.occupiedDomains` — unused field** | В `resolveStickyState` вычисляется список занятых доменов sticky-экспериментов, но в дальнейшем алгоритме не используется | Нет функционального эффекта: конфликт с sticky-экспериментами обнаруживается через `findExternalDomainWinner` → DB-запрос `SubjectParticipationRepository`. Код безвреден, но является dead code. |

---

## 8. Решения, принятые самостоятельно (не закреплены в ТЗ)

ТЗ намеренно оставляет многие детали реализации на усмотрение участника. Этот раздел объясняет конкретные решения, принятые там, где ТЗ формулирует «что», но не «как».

### 8.1 Агрегации метрик: три типа вместо хардкода

**Что сказано в ТЗ:** «Метрики задаются как настраиваемые вычисления по входящим событиям (правила агрегации задаёт команда/аналитик)» — без конкретного формата.

**Как реализовано:** `MetricDefinition.aggregation` хранит JSONB-конфиг. `MetricCalculationService` поддерживает три типа агрегации:

| Тип | Описание | JSONB-конфиг | Пример метрики |
|---|---|---|---|
| `count` | Число событий заданного типа | `{"type":"count","event":"click"}` | число кликов |
| `ratio` | Отношение двух счётчиков (с защитой от деления на 0) | `{"type":"ratio","numerator_event":"click","denominator_event":"exposure"}` | CTR, error rate, конверсия |
| `average` | Среднее по числовому полю из `event.properties` | `{"type":"average","event":"latency","field":"duration_ms"}` | средняя задержка |

**SQL под капотом:**
- `count` и `ratio` → `COUNT(*)` с фильтром по `event_type`, `experiment_id`, `variant_id`, временному окну.
- `average` → `AVG(CAST(properties ->> :field AS DOUBLE PRECISION))` — числовой JSONB-ключ.

**Почему так:** аналитик создаёт метрику один раз через `POST /metrics` с нужным JSONB-конфигом и затем переиспользует её в любых экспериментах. Новый тип агрегации добавляется в `switch` без изменения схемы БД.

**Где в коде:** `MetricCalculationService.java`, `MetricDefinition.java`, `EventRepository.countByExperiment()`, `EventRepository.avgField()`.

---

### 8.2 Статус ROLLBACK: девятый статус, не описанный в ТЗ

**Что сказано в ТЗ:** описаны 8 статусов (DRAFT → IN_REVIEW → APPROVED → RUNNING ↔ PAUSED → COMPLETED → ARCHIVED, REJECTED). Действие guardrail «откат к контрольному варианту» описано на бизнес-уровне, но без отдельного статуса.

**Как реализовано:** добавлен статус `ROLLBACK` — отдельное состояние между `RUNNING` и `COMPLETED`:

```
RUNNING → ROLLBACK → COMPLETED
```

`ROLLBACK` означает: эксперимент остановлен автоматически по guardrail с действием `ROLLBACK_TO_CONTROL`, а не по решению команды. Это отличается от `PAUSED` (ручная пауза) по семантике и аудиту.

**Почему отдельный статус, а не просто PAUSED:**
- В отчёте и аудите сразу видно, что остановка была автоматической и принудительной, а не ручной.
- `ROLLBACK` не позволяет возобновить (`resume`) эксперимент — только завершить (`complete`). Из `PAUSED` можно продолжить.
- `GuardrailTrigger` хранит `action=ROLLBACK` и этот же статус виден в `GET /experiments/{id}`, что делает причину остановки самоочевидной.

**Где в коде:** `ExperimentStatus.java` (переходы), `GuardrailEnforcementService.triggerGuardrail()`, `ExperimentLifecycleService.rollbackToControl()`.

---

### 8.3 Experiment Salt для MurmurHash3

**Что сказано в ТЗ:** «платформа должна обеспечивать детерминизм и stickiness» — без указания алгоритма.

**Как реализовано:** при создании эксперимента генерируется `experimentSalt` (UUID). Бакет вычисляется как:

```
bucket = MurmurHash3.hash32(subjectId + experimentSalt) % 10000
```

**Зачем соль:** без соли один и тот же `subjectId` попадал бы в одинаковые бакеты во всех экспериментах. Пользователь-«счастливчик» всегда оказывался бы в экспериментальной группе, а пользователь-«неудачник» — всегда в контрольной. Соль делает распределение по экспериментам независимым.

**Важно:** соль фиксируется при создании и не меняется — это часть «заморозки» конфигурации после старта. Изменение соли нарушило бы stickiness.

**Где в коде:** `Experiment.experimentSalt`, `DecisionService.assignVariant()`, `MurmurHash3.java`.

---

### 8.4 EventAuditLog: отдельная таблица для Data Quality

**Что сказано в ТЗ:** описана нужда в Data Quality (раздел C8), но не специфицировано, как хранить историю ingestion-попыток.

**Как реализовано:** при каждом вызове `POST /events` каждое событие записывается в таблицу `event_audit_log` (changeset `009`) с полями:

| Поле | Значение |
|---|---|
| `experiment_id` | к какому эксперименту |
| `event_id` | идентификатор события |
| `event_type_key` | тип события |
| `status` | `ACCEPTED` / `REJECTED` / `DUPLICATE` |
| `rejection_reason` | причина отклонения (если REJECTED) |
| `received_at` | серверное время приёма |

**Зачем отдельная таблица, а не флаг в `events`:** отклонённые и дублирующиеся события не сохраняются в `events` (это правильно — нет смысла хранить мусор). Но для DataQuality-дашборда нужно знать: сколько было попыток, сколько отклонено и почему. `event_audit_log` хранит именно это — без загрязнения основной аналитической таблицы.

**Где в коде:** `EventAuditLog.java`, `EventAuditLogRepository.java`, `EventService.saveAuditLog()`, `DataQualityService.java`.

---

### 8.5 Delivery Latency: измерение задержки доставки событий

**Что сказано в ТЗ:** «события могут приходить с задержкой» — без требования измерять эту задержку численно.

**Как реализовано:** таблица `events` хранит два временны́х поля:
- `event_timestamp` — время события по часам клиента (SDK передаёт в теле запроса).
- `received_at` — серверное время приёма (выставляется в `EventService` при инжесте).

Задержка доставки = `received_at − event_timestamp`. `DataQualityService` вычисляет:
- `avgDeliveryLatencyMs` → `AVG(EXTRACT(EPOCH FROM (received_at - event_timestamp)) * 1000)`
- `p95DeliveryLatencyMs` → `PERCENTILE_CONT(0.95) WITHIN GROUP (ORDER BY ...)`

**Зачем p95:** среднее скрывает хвост распределения. Если у 5% событий задержка 10+ минут — это сигнал о проблеме с батчингом или ретраями на клиенте.

**Где в коде:** `Event.receivedAt`, `EventRepository.avgDeliveryLatencyMs()`, `EventRepository.p95DeliveryLatencyMs()`, `DataQualityService.getDataQuality()`.

---

### 8.6 Traffic Skew Detection

**Что сказано в ТЗ:** Data Quality должна показывать «перекос трафика: фактическое распределение показов по вариантам против ожидаемого по весам».

**Как реализовано:** `DataQualityService` считает фактический процент `exposure`-событий на каждый вариант и сравнивает с весом варианта из конфигурации. Ответ содержит массив `trafficSkew`:

```json
"trafficSkew": [
  { "variantKey": "blue", "expectedPercent": 50.0, "actualPercent": 52.3, "skewPercent": 2.3 },
  { "variantKey": "red",  "expectedPercent": 50.0, "actualPercent": 47.7, "skewPercent": -2.3 }
]
```

**Граница:** это informational-сигнал (предупреждение), а не автоматический останов. SRM-детектор (χ²-тест) не реализован — это явное ограничение (см. раздел 7).

**Где в коде:** `DataQualityService.buildTrafficSkew()`, `DataQualityResponse.VariantSkew`.

---

### 8.7 Invite Token IAM

**Что сказано в ТЗ:** «Admin управляет пользователями: создание, изменение, назначение ролей» — без указания механизма регистрации.

**Как реализовано:** открытой регистрации нет. Пользователи создаются через invite-flow:
1. Admin вызывает `POST /invites` с `{email, role}` → создаётся `InviteToken` (UUID, TTL 72 часа).
2. Приглашённый использует токен: `POST /auth/register` с `{inviteToken, password}` → создаётся `User` с предустановленной ролью.
3. Токен одноразовый и уничтожается при использовании.

**Почему так:** без invite-механизма любой желающий мог бы зарегистрироваться с произвольной ролью. Invite гарантирует, что только Admin контролирует состав пользователей и их роли, что соответствует требованию «Admin управляет пользователями».

**Где в коде:** `InviteToken.java`, `InviteService.java`, `InviteController.java`, `AuthService.register()`.

---

### 8.8 Experiment Versioning: снимок конфигурации на каждый переход

**Что сказано в ТЗ:** «версия конфигурации — номер версии (стартует с 1) для отслеживания изменений. Нужно хранить все версии экспериментов» — без указания формата хранения.

**Как реализовано:** таблица `experiment_versions` хранит снимок (snapshot) для каждого перехода статуса:

| Поле | Описание |
|---|---|
| `experiment_id` | FK на experiment |
| `version` | инкрементный номер (1, 2, 3...) |
| `status` | статус на момент создания версии |
| `configuration_snapshot` | JSONB-снимок полной конфигурации (варианты, веса, таргетинг, guardrails) |
| `changed_by` | кто совершил переход |
| `created_at` | когда |

**Почему JSONB-снимок, а не диф:** при аудите важно знать *точное состояние* на момент старта, а не то, что изменилось. Снимок позволяет воспроизвести любую историческую конфигурацию без join по нескольким таблицам.

**Новый цикл ревью:** При переходе `CHANGES_REQUESTED` (approver запрашивает изменения) и при вызове `rework()` (experimenter переоткрывает отклонённый эксперимент) поле `experiment.version` инкрементируется. Проверка дублирования голоса выполняется по `(experimentId, reviewerId, experimentVersion)`, поэтому без инкремента версии тот же approver получал бы `REVIEWER_ALREADY_VOTED` при повторном голосовании в новом цикле. Инкремент версии явно отделяет один цикл ревью от другого.

**Где в коде:** `ExperimentVersion.java`, `ExperimentLifecycleService` (создаёт версию при каждом `save()`; инкрементирует версию в `setNewStatus(CHANGES_REQUESTED)` и `rework()`).

---

### 8.9 requiresExposure на MetricDefinition

**Что сказано в ТЗ:** «для каждого типа события задаётся политика атрибуции — требовать ли факт показа». Это уровень `EventType`. Уровень `MetricDefinition` в ТЗ не упоминается.

**Как реализовано:** у `MetricDefinition` есть флаг `requiresExposure` (boolean, default: `true`). Он работает аналогично полю у `EventType`, но на уровне метрики:

- `requiresExposure=true` (default) → в расчёт метрики берутся только события с `exposureConfirmed=true`.
- `requiresExposure=false` → события берутся независимо от подтверждения экспозиции (полезно для технических/фоновых метрик, например, средней задержки на всём трафике).

**Почему на уровне метрики, а не только EventType:** один и тот же тип события (`latency`) может участвовать в разных метриках с разной семантикой — для guardrail-метрики задержки на экспериментальном трафике нужна экспозиция, а для глобальной baseline-метрики — нет.

**Где в коде:** `MetricDefinition.requiresExposure`, `MetricCalculationService` (фильтр при запросе), `MetricController`.

---

### 8.10 SubjectParticipations: хранение активных участий для cooldown

**Что сказано в ТЗ:** «платформа должна поддерживать cooldown-периоды и ограничение числа одновременных экспериментов на субъекта» — без указания механизма отслеживания.

**Как реализовано:** таблица `subject_participations` хранит запись `{subjectId, experimentId, enrolledAt, exitedAt}` на каждое участие субъекта в эксперименте:

- При назначении варианта → `enrolledAt` заполняется.
- При завершении/паузе эксперимента → `exitedAt` заполняется через `@Scheduled`-задачу.
- `ParticipationPolicyService` считает: сколько записей у субъекта с `exitedAt IS NULL` (активные участия), и проверяет cooldown через `MAX(exitedAt)`.

**Почему отдельная таблица, а не COUNT по `decisions`:** `decisions` хранит историю всех решений, включая `DEFAULT`-ответы. Считать активные эксперименты по `decisions` — дорого и неточно (один субъект может иметь тысячи решений). `subject_participations` — компактная таблица только с фактами участия в экспериментах.

**Где в коде:** `SubjectParticipation.java`, `SubjectParticipationRepository.java`, `ParticipationPolicyService.java`, `DecisionService.checkParticipation()`.

---

### 8.11 Conflict Domains, Priority и Bid: алгоритм разрешения конфликтов

**Что сказано в ТЗ:** раздел 11 описывает необходимость разрешать конфликты между экспериментами. Упоминаются «конфликтные домены» (список доменов на эксперимент) и три стратегии (mutual exclusion, конкурентный выбор по ставке, priority tiers). Конкретный алгоритм не зафиксирован — отдан на усмотрение участника.

**Как реализовано:** все три механизма реализованы в полном объёме:
- **Mutual exclusion** — через `conflictDomains: List<String>`: внутри одного домена на субъекта одновременно может быть только один активный эксперимент.
- **Priority tiers** — `priority: int` (первичный критерий победителя домена).
- **Bid-based selection** — `bid: BigDecimal` (вторичный критерий при равном приоритете — аналог конкурентной ставки).

**Почему нет отдельного поля `conflictPolicy`:** ТЗ 11.3 допускает «политику конфликта» как атрибут эксперимента. Вместо введения отдельного enum-поля (`MUTUAL_EXCLUSION` / `BID` / `PRIORITY`) в реализации используется единый детерминированный алгоритм, охватывающий все три стратегии через комбинацию `priority` и `bid`:
- `priority=0, bid=0` для всех → детерминированный UUID tie-break (mutual exclusion без предпочтений);
- разные `priority` → priority tiers;
- равный `priority`, разный `bid` → bid-based selection.
Это упрощает API (меньше полей) и исключает противоречия между полями (например, `conflictPolicy=BID` при `bid=0`).

**Возвращаемый тип:** метод возвращает `ConflictResolutionResult(Set<UUID> allowedIds, Map<UUID, UUID> lostToMap)`:
- `allowedIds` — эксперименты, в которые субъект **может** быть зачислен.
- `lostToMap` — словарь `{проигравший → победитель}`, используется для заполнения `Decision.reason = DOMAIN_CONFLICT` с указанием, кому именно уступил эксперимент.

---

#### Поля на `Experiment`

| Поле | Тип | По умолчанию | Описание |
|---|---|---|---|
| `conflictDomains` | `List<String>` (JSONB) | `[]` | Список зон продукта. Эксперимент участвует в domain-исключении для **каждого** домена из списка. Пример: `["checkout_ui", "search_ranking"]`. Пустой список — нет доменных ограничений. |
| `priority` | `int` | `0` | Первичный числовой приоритет. Побеждает эксперимент с **наибольшим** числом. |
| `bid` | `BigDecimal` | `0` | Вторичный критерий при равном приоритете. Аналог ставки в конкурентной модели. Побеждает **наибольший** bid. |

При полном равенстве `priority` и `bid` — детерминированный tie-breaker по UUID (меньший UUID побеждает).

---

#### Алгоритм `determineAllowedExperiments` (пошагово)

Вызывается один раз в начале каждого `POST /decide` для всего батча запрошенных флагов. Возвращает `ConflictResolutionResult`.

```
1. collectRunningCandidates(flagKeys)
   → Из Redis-кэша собрать все RUNNING-эксперименты для запрошенных flagKeys.
   → Если список пуст → сразу вернуть пустой ConflictResolutionResult.

2. resolveStickyState(subjectId, candidates)
   → Для каждого кандидата: найти SubjectParticipation (subjectId + experimentId).
   → Если participation != null && releasedAt == null → субъект уже в этом эксперименте (sticky).
   → Sticky-эксперименты сразу идут в allowedIds.

3. isCooldownActive(subjectId, policy)
   → Если cooldownSeconds > 0: найти MAX(releasedAt) для субъекта.
   → Если now < releasedAt + cooldown → вернуть только stickyIds (новые зачисления блокированы).

4. filterNewCandidates(subjectId, candidates, sticky, cooldownActive, lostToMap)
   → Исключить sticky-эксперименты (уже в allowedIds).
   → Для каждого не-sticky кандидата с непустым conflictDomains: вызвать
     findExternalDomainWinner(subjectId, exp) — спросить БД: есть ли у субъекта активное
     участие в ДРУГОМ эксперименте с пересекающимся доменом (cross-batch conflict)?
     Если есть → добавить в lostToMap {кандидат → внешний победитель} и исключить из filteredNew.
   → Это обеспечивает cross-batch conflict detection.

5. resolveBatchDomainWinners(filteredNew)
   → Для каждого домена из всех кандидатов: выбрать победителя по
     priority DESC → bid DESC → id ASC.
   → Возвращает Map<domain → winner>.

6. collectSurvivors(filteredNew, domainWinners, lostToMap)
   → Для каждого кандидата: если он участвует в домене и не является победителем —
     вызвать findBatchLoserWinner → добавить в lostToMap.
   → Возвращает список survivors (только победители доменов + эксперименты без домена).

7. Сортировка survivors
   → Comparator.comparingInt(priority).reversed()
               .thenComparing(Comparator.comparing(bid).reversed())
               .thenComparing(id)

8. applyCapPolicy(subjectId, policy, survivors, lostToMap)
   → availableSlots = max(0, policy.maxConcurrentExperiments - activeCount)
   → Эксперименты за пределами слота → добавить в lostToMap с победителем = null.
   → Усечь survivors до availableSlots.

9. Вернуть ConflictResolutionResult(
       buildAllowedSet(sticky.ids(), survivors, lostToMap),
       lostToMap
   ).
```

---

#### Причины отказа (Decision.reason)

Когда эксперимент не попал в `allowedIds`, `resolveRejectionReason` определяет конкретную причину:

| Причина | Условие |
|---|---|
| `DOMAIN_CONFLICT` | У субъекта уже есть активное участие в другом эксперименте с пересекающимся доменом (cross-batch или same-batch) |
| `MAX_EXPERIMENTS` | Количество активных участий >= `policy.maxConcurrentExperiments` |
| `COOLDOWN` | `now < lastReleaseAt + cooldownSeconds` |
| `TRAFFIC_EXCLUDED` | Участие в эксперименте разрешено, но MurmurHash3-бакет >= `trafficPercentage` |
| `DEFAULT` | Нет активного эксперимента, или таргетинг не совпал |
| `ROLLBACK` | Эксперимент в статусе `ROLLBACK` — возвращается значение контрольного варианта |
| `EXPERIMENT` | Субъект успешно зачислен, возвращается назначенный вариант |

---

#### Два сценария конфликта

**Сценарий A — same-batch conflict** (оба флага в одном `POST /decide`):

```
POST /decide { flagKeys: ["checkout_title", "checkout_layout"] }

determineAllowedExperiments вызывается один раз для обоих.
checkout_title (priority=10, bid=5.0) + checkout_layout (priority=10, bid=2.0)
  → оба кандидаты с conflictDomains=["checkout_ui"].
resolveBatchDomainWinners: checkout_title побеждает (bid выше), checkout_layout → lostToMap.
allowedIds = { checkout_title_exp_id }.

Результат:
  checkout_title → EXPERIMENT (variant assigned)
  checkout_layout → DOMAIN_CONFLICT (default value returned)
```

**Сценарий B — cross-batch conflict** (флаги в разных запросах):

```
Запрос 1: POST /decide { flagKeys: ["checkout_title"] }
  → субъект зачислен в checkout_title (SubjectParticipation создана).

Запрос 2: POST /decide { flagKeys: ["checkout_layout"] }
  → filterNewCandidates → findExternalDomainWinner: найдена активная participation
    для домена "checkout_ui" из предыдущего батча.
  → checkout_layout → lostToMap, не попадает в filteredNew.

Результат:
  checkout_layout → DOMAIN_CONFLICT
```

---

#### Детерминированность при равных приоритете и bid

Три уровня tie-breaking гарантируют уникальный и воспроизводимый результат:

```java
survivors.sort(
    Comparator.comparingInt(ExperimentDecisionInfo::priority).reversed()
              .thenComparing(Comparator.comparing(ExperimentDecisionInfo::bid).reversed())
              .thenComparing(ExperimentDecisionInfo::id)
);
```

UUID сортируются лексикографически — при любых входных данных результат детерминирован.

---

**Где в коде:** `DecisionService.determineAllowedExperiments()`, `isCooldownActive()`, `filterNewCandidates()`, `findExternalDomainWinner()`, `resolveBatchDomainWinners()`, `collectSurvivors()`, `findBatchLoserWinner()`, `applyCapPolicy()`, `buildAllowedSet()`, `resolveRejectionReason()`. Поля эксперимента: `Experiment.conflictDomains`, `Experiment.priority`, `Experiment.bid`. Таблица БД: `experiments.conflict_domains` (JSONB), `experiments.priority`, `experiments.bid`.

---

### 8.12 Enforce-on-complete: проверка `isComplete=true`, а не просто existence

**Что сказано в ТЗ:** «Не давать закрыть процесс без заполненного learning (если включена политика)» — без определения, что значит «заполненный».

**Как реализовано:** `ExperimentLifecycleService.complete()` вызывает `learningRepository.existsByExperimentIdAndIsCompleteTrue(experimentId)`. Недостаточно просто создать черновую запись learning — поле `isComplete` должно быть явно выставлено в `true` (через `POST /experiments/{id}/learning` с `{"complete": true}` или `PATCH` с `{"isComplete": true}`).

**Почему existence-check недостаточен:** learning может существовать в черновом состоянии (гипотеза записана, но вывод не сформулирован). Допускать завершение эксперимента по частично заполненному learning означало бы разрешать «закрытие» без фактической рефлексии. Поле `isComplete` — явный сигнал от команды: «мы осмыслили результат и готовы зафиксировать знание».

**Включение по умолчанию:** `learning.enforce-on-complete=true` (`LEARNING_ENFORCE_ON_COMPLETE=true`). Отключить можно через env-переменную. E2E-тесты создают `isComplete=true` learning перед вызовом `/complete`.

**Ошибка при нарушении:** `409 Conflict` с `errorCode: LRN_003 (LEARNING_REQUIRED_FOR_COMPLETION)`.

**Где в коде:** `ExperimentLifecycleService.complete()` (строка с `existsByExperimentIdAndIsCompleteTrue`), `ExperimentLearningRepository.existsByExperimentIdAndIsCompleteTrue()`, `application.yml` (`learning.enforce-on-complete`), `ErrorCode.LEARNING_REQUIRED_FOR_COMPLETION`.

---

### 8.13 Shareable Report Links: opaque UUID token вместо JWT-protected URL

**Что сказано в ТЗ:** «8.4 Постоянная ссылка на отчёт с выбранным окном» — без указания механизма аутентификации.

**Как реализовано:** двухшаговая схема:

1. Авторизованный пользователь вызывает `POST /experiments/{id}/report/share` с опциональным `from`/`to`-окном → система генерирует случайный `UUID token`, сохраняет `ReportShareLink` в БД, возвращает `{ token, shareUrl: "/report/shared/{token}" }`.
2. Любой (без авторизации) может обратиться к `GET /report/shared/{token}` → система находит `ReportShareLink` по токену → делегирует в `ReportService.getReport(experimentId, fromTs, toTs)` → возвращает полный отчёт.

**Почему opaque UUID, а не signed JWT:**
- JWT содержал бы `experimentId` + `from`/`to` в пейлоаде — это означало бы, что любой, кто знает схему, мог бы подобрать другой `experimentId`. UUID token полностью непредсказуем.
- JWT с коротким TTL противоречит требованию «постоянная ссылка». UUID token в БД — постоянный до явного удаления.
- JWT без секретной части (unsigned) — небезопасен. JWT с секретом усложняет реализацию без выгоды в данном контексте.

**Окно времени фиксируется при создании ссылки:** `from`/`to` хранятся в `report_share_links.from_ts`/`to_ts`. Одна и та же ссылка всегда показывает отчёт за тот же период — «постоянная» в смысле воспроизводимости результата.

**Безопасность:** токен — 128-бит случайности UUID v4; брутфорс практически невозможен. Нет срока действия по умолчанию (ТЗ требует «постоянная»). Отозвать ссылку можно только через прямое удаление строки в БД.

**SecurityConfig:** `GET /report/shared/**` → `permitAll()`. Остальные эндпоинты (`POST /report/share`) требуют авторизации с любой ролью (`ADMIN`, `EXPERIMENTER`, `APPROVER`, `VIEWER`).

**Где в коде:** `ReportShareLink.java`, `ReportShareLinkRepository.java`, `ReportShareLinkResponse.java`, `ShareableLinkService.java`, `SharedReportController.java`, `InsightController.createShareLink()`, `SecurityConfig` (permitAll для `/report/shared/**`), `ErrorCode.SHARE_LINK_NOT_FOUND (INS_002)`, changeset `010-report-links-schema.sql`.
