# Отчёт по тестированию: Halcyon A/B Platform

## 1. Общая статистика

| Показатель | Значение |
|---|---|
| Всего тестов | **944** |
| Тестовых классов | **221** |
| Пройдено | **944** (100%) |
| Провалено | **0** |
| Пропущено | **0** |
| Coverage (instructions) | **93%** |
| Coverage (branches) | **84%** |
| Coverage (lines) | **92%** |
| Coverage (methods) | **94%** |

### Конфигурация JaCoCo

JaCoCo настроен в `build.gradle.kts`:

```kotlin
jacoco {
    toolVersion = "0.8.12"
}

tasks.jacocoTestReport {
    dependsOn(tasks.test)
    reports {
        xml.required = true
        html.required = true
        html.outputLocation = layout.buildDirectory.dir("reports/jacoco/html")
    }
}

tasks.withType<Test> {
    useJUnitPlatform()
    finalizedBy(tasks.jacocoTestReport)
}
```

Отчёт генерируется автоматически после каждого запуска тестов. HTML-отчёт: `build/reports/jacoco/html/index.html`.

---

## 2. Команды запуска

```bash
# Полная сборка: spotless + компиляция + все тесты + JaCoCo-отчёт
./gradlew spotlessApply && ./gradlew build

# Только тесты (JaCoCo-отчёт генерируется автоматически после тестов)
./gradlew test

# Генерация JaCoCo-отчёта отдельно (если тесты уже выполнены)
./gradlew jacocoTestReport

# Просмотр HTML-отчёта покрытия (macOS)
open build/reports/jacoco/html/index.html

# Запуск конкретного тестового класса
./gradlew test --tests "com.halcyon.platform.experiment.e2e.ExperimentLifecycleE2eTest"

# Запуск конкретного тестового метода
./gradlew test --tests "com.halcyon.platform.decide.service.DecisionServiceTest.shouldReturnDefaultWhenNoExperiment"

# Запуск всех тестов одного пакета
./gradlew test --tests "com.halcyon.platform.dsl.*"

# Запуск с подробным выводом
./gradlew test --info

# Проверка форматирования кода (linten, используется в CI)
./gradlew spotlessCheck

# Автоматическое форматирование кода
./gradlew spotlessApply

# Полная очистка и пересборка
./gradlew clean build
```

---

## 3. Структура тестовых наборов

### 3.1 Unit-тесты сервисов (~500+ тестов)

Тесты сервисного слоя используют Mockito для моканья репозиториев и внешних зависимостей. Каждый тест изолирован: никакого контекста Spring, никакой БД.

#### Модуль `experiment`

| Тестовый класс | Количество тестов | Описание |
|---|---|---|
| `ExperimentServiceTest` | 20+ | CRUD экспериментов: создание, получение, обновление, удаление. Проверяет корректное удаление связанных объектов (guardrail_triggers, experiment_versions). |
| `ExperimentLifecycleServiceTest` | 40+ | Все переходы статусов: DRAFT→IN_REVIEW→APPROVED→RUNNING→PAUSED→COMPLETED→ARCHIVED. Ревью (APPROVE/REJECT), rework (REJECTED→DRAFT), rollback, pause/resume, complete с outcome. Проверяет блокировки и InvalidTransitionException. |
| `ExperimentValidationServiceTest` | 15 | Валидация вариантов: сумма весов должна быть 100, ровно один контрольный вариант, уникальность ключей, привязка метрик к существующим MetricDefinition. |
| `ApproverGroupServiceTest` | 10+ | CRUD групп одобряющих: создание, добавление/удаление участников, получение группы по experimenterId, fallback-поведение при отсутствии группы. |
| `GuardrailEnforcementServiceTest` | 10+ | Проверяет scheduled-проверку метрик: когда метрика превышает threshold — создаётся `GuardrailTrigger`, эксперимент переходит в PAUSED (action=PAUSE) или ROLLBACK. |

#### Модуль `decide`

| Тестовый класс | Количество тестов | Описание |
|---|---|---|
| `DecisionServiceTest` | 20+ | Полная логика принятия решений: default (нет эксперимента), default (не прошёл таргетинг), EXPERIMENT (попал в вариант), stickiness (повторный запрос для того же subjectId возвращает тот же вариант), MurmurHash3-бакетинг. |
| `ParticipationPolicyServiceTest` | 5+ | CRUD политики участия: maxConcurrentExperiments, cooldownSeconds. |

#### Модуль `flag`

| Тестовый класс | Количество тестов | Описание |
|---|---|---|
| `FeatureFlagServiceTest` | 10+ | CRUD флагов: создание с валидацией типа значения, обновление defaultValue, активация/деактивация, обнаружение дубликатов по flagKey. |
| `ValueTypeValidatorTest` | 5+ | Проверка валидности значений для каждого ValueType: STRING, BOOLEAN, NUMBER, JSON. |

#### Модуль `event`

| Тестовый класс | Количество тестов | Описание |
|---|---|---|
| `EventServiceTest` | 12 | Batch-инжест событий: accepted (всё корректно), rejected (неизвестный eventTypeKey или отсутствие required fields), duplicate (повторная отправка того же eventId). Ретроактивная подтверждение exposure через `confirmExposureByDecisionId()`. |
| `EventTypeServiceTest` | 8+ | CRUD каталога типов событий: создание, получение по key, проверка уникальности, обнаружение EVENT_TYPE_ALREADY_EXISTS. |

#### Модуль `metric`

| Тестовый класс | Количество тестов | Описание |
|---|---|---|
| `MetricDefinitionServiceTest` | 8+ | CRUD метрик: создание, получение по metricKey, обновление, удаление, поиск. |
| `MetricCalculationServiceTest` | 6+ | Расчёт трёх типов агрегации: `count` (COUNT событий), `ratio` (COUNT numerator / COUNT denominator), `average` (AVG поля из properties). |

#### Модуль `report`

| Тестовый класс | Количество тестов | Описание |
|---|---|---|
| `ReportServiceTest` | 5+ | Формирование отчёта по эксперименту: разбивка по вариантам, фильтрация по временному окну (from/to), включение guardrail triggers в отчёт. |

#### Модуль `insight`

| Тестовый класс | Количество тестов | Описание |
|---|---|---|
| `DataQualityServiceTest` | 5 | Data quality indicators: rejection/duplicate rates, attribution completeness (exposureConfirmed ratio), traffic skew (actual vs expected per variant), top rejection reasons. Edge case: пустой audit log → zero rates. |
| `SegmentationServiceTest` | 3 | Сегментация метрик по event properties: segment by country с ratio-метрикой (2 варианта), отсутствующий ключ → пустые сегменты, обнаружение доступных ключей через `jsonb_object_keys`. |
| `ExportServiceTest` | 2 | CSV-экспорт отчёта: корректные заголовки и данные (`variant_key,is_control,metric_key,value`), пустой отчёт → только header. |
| `InsightControllerTest` | 4 | HTTP-контроллер: data-quality → 200, segment-keys → 200, segmented-report → 200, export CSV → 200 с `Content-Type: text/csv`. |
| `ShareableLinkServiceTest` | 5 | Сервис постоянных ссылок: создание ссылки (token + shareUrl), несуществующий эксперимент → 404, сохранение from/to в ответе, валидный token → делегирует в ReportService, неизвестный token → SHARE_LINK_NOT_FOUND. |
| `SharedReportControllerTest` | 2 | Публичный эндпоинт GET /report/shared/{token}: валидный token → 200 с телом отчёта; неизвестный token → NotFoundException (→ 404). |

#### Модуль `notification`

| Тестовый класс | Количество тестов | Описание |
|---|---|---|
| `NotificationDispatchServiceTest` | 7+ | Диспетчеризация уведомлений: поиск подходящих правил, дедупликация по fingerprint (hash от eventType + experimentId), rate limiting (счётчик per rule per window), поведение при ошибке отправки. |
| `NotificationRuleServiceTest` | 5+ | CRUD правил уведомлений: привязка к каналу, фильтры по sourceType и eventType, настройка rateLimitCount/rateLimitWindowSeconds/dedupWindowSeconds. |
| `NotificationChannelServiceTest` | 5+ | CRUD каналов уведомлений: TELEGRAM, SLACK, EMAIL. Конфигурация хранится как JSONB. |
| `NotificationMessageRendererTest` | 3+ | Рендеринг сообщений по шаблону с подстановкой placeholders (experimentName, variantKey, metricKey и т.д.). |
| `ChannelSenderRegistryTest` | 3+ | Lookup sender по типу канала: TELEGRAM → TelegramChannelSender, SLACK → SlackChannelSender, EMAIL → EmailChannelSender. |

#### Модуль `learning`

| Тестовый класс | Вложенные классы | Описание |
|---|---|---|
| `LearningServiceTest` | `Create`, `Update`, `Get`, `Search`, `FindSimilar` | Управление накопленными знаниями из завершённых экспериментов. |

Вложенные классы `LearningServiceTest`:

| Nested class | Тесты |
|---|---|
| `Create` | Создание learning-записи при завершении эксперимента. |
| `Update` | Обновление existing learning (notes, tags). |
| `Get` | Получение по ID, не найден → NOT_FOUND. |
| `Search` | Полнотекстовый поиск по описанию и тегам. |
| `FindSimilar` | Поиск похожих экспериментов: по `flagKey`, по тегам (пересечение), по `guardrailMetric` (тот же guardrail-ключ), по `variantCount` (то же количество вариантов). |

#### Модуль `iam`

| Тестовый класс | Количество тестов | Описание |
|---|---|---|
| `AuthServiceTest` | 10+ | Login (успех, неверный пароль, неактивный пользователь), refresh token (успех, истёкший, невалидный), logout (инвалидация refresh token). |
| `UserServiceTest` | 10+ | CRUD пользователей: создание, активация через инвайт, обновление роли, удаление, поиск по email. |
| `InviteServiceTest` | 8+ | Полный flow инвайта: создание invite с токеном, принятие (accept), повторная отправка (resend), истечение срока (expire by scheduler). |

---

### 3.2 Controller-тесты (~150+ тестов)

Controller-тесты используют `@WebMvcTest` (MockMvc slice). Spring поднимает только веб-слой (контроллеры, фильтры безопасности) без реального сервисного слоя. Все сервисы мокируются через `@MockBean`. Тесты проверяют HTTP-статусы, тела ответов, валидацию запросов и авторизацию.

| Тестовый класс | Количество тестов | Описание |
|---|---|---|
| `ExperimentControllerTest` | 16+ | Все эндпоинты управления экспериментами: GET (список, один), POST (создание), PATCH (обновление), DELETE. Проверка ролей (EXPERIMENTER, APPROVER, VIEWER). Lifecycle-эндпоинты (submit-review, review, start, pause, resume, complete, archive, rework). |
| `FeatureFlagControllerTest` | 4+ | CRUD флагов: создание (201), получение (200), обновление (200), 404 при отсутствии. |
| `DecisionControllerTest` | 4+ | POST /decide: корректный запрос (200), невалидный (400), пустые flagKeys (400). |
| `EventControllerTest` | 3+ | POST /events: batch-инжест, пустой массив событий (400), валидация обязательных полей. |
| `EventTypeControllerTest` | 4+ | CRUD типов событий: создание (201), получение (200), конфликт дублей (409). |
| `MetricControllerTest` | 4+ | CRUD метрик: создание (201), получение по metricKey, обновление, удаление. |
| `ReportControllerTest` | 3+ | GET /experiments/{id}/report: с параметрами from/to, без from/to, несуществующий эксперимент (404). |
| `ApproverGroupControllerTest` | 5+ | GET/PUT approver groups: получение группы по experimenterId, создание/обновление, добавление/удаление участников. |
| `ParticipationPolicyControllerTest` | 3+ | GET/PUT политики участия: получение, обновление. |
| `AuthControllerTest` | 4+ | POST /auth/login (200 + токен), POST /auth/refresh (200), POST /auth/logout (204), невалидные credentials (401). |
| `UserControllerTest` | 7+ | CRUD пользователей: список, создание (201 + invite token), обновление роли, удаление. Проверка доступа: только ADMIN. |
| `InviteControllerTest` | 3+ | POST /invites/accept: принятие инвайта с установкой пароля. |

---

### 3.3 DSL-тесты (~60+ тестов)

Модуль targeting DSL реализует мини-язык для правил таргетинга пользователей. Тесты DSL полностью изолированы (никаких зависимостей от Spring или БД).

| Тестовый класс | Количество тестов | Описание |
|---|---|---|
| `TargetingParserTest` | 15+ | Парсинг строковых правил в AST: AND/OR/NOT-операции, операторы сравнения (==, !=, IN, NOT_IN, >, >=, <, <=), строковые и числовые значения, вложенность скобок. |
| `TargetingValidatorTest` | 5+ | Валидация синтаксиса до парсинга: синтаксические ошибки, незакрытые скобки, невалидные операторы. |
| `TargetingEvaluatorTest` | 15+ | Вычисление AST с реальными атрибутами субъекта: true/false, отсутствующий атрибут (пропуск), null-значения, составные условия. |
| `ValueComparatorTest` | 10+ | Попарное сравнение значений: STRING (лексикографическое), NUMBER (числовое), BOOLEAN, DATE (ISO-8601). |
| `ComparisonNodeTest` | 5+ | Узлы AST типа ComparisonNode: поля, операторы, сериализация. |
| `ComparisonOperatorTest` | 8+ | Все операторы: `EQ`, `NEQ`, `GT`, `GTE`, `LT`, `LTE`, `IN`, `NOT_IN`. Корректность применения к каждому типу данных. |
| `LogicalNodeTest` | 3+ | Логические узлы AND, OR, NOT: short-circuit evaluation, корректность при всех комбинациях true/false. |
| `TargetingEngineTest` | 5+ | Интеграция parser + evaluator: end-to-end проверка от строки правила до результата `true/false`. |

---

### 3.4 Infrastructure-тесты (~50+ тестов)

Тесты инфраструктурных компонентов: обработка ошибок, безопасность, утилиты.

| Тестовый класс | Количество тестов | Описание |
|---|---|---|
| `GlobalExceptionHandlerTest` | 18+ | Проверка `@ControllerAdvice`: каждый тип исключения (NotFoundException, ConflictException, ValidationException, AccessDeniedException, MethodArgumentNotValidException и т.д.) маппируется на правильный HTTP-статус и ErrorCode. |
| `ErrorResponseTest` | 2+ | Структура DTO ошибки: поля message, errorCode, status, timestamp. |
| `ExceptionHierarchyTest` | 5+ | Иерархия исключений: HalcyonException → более специфичные. Корректные суперклассы. |
| `ProbeControllerTest` | 2+ | GET /health (200), GET /ready (200): эндпоинты отвечают без авторизации. |
| `ValidEnumValidatorTest` | 3+ | Кастомный валидатор `@ValidEnum`: корректное значение из enum проходит, некорректное — возвращает 400. |
| `HealthMapperTest` | 2+ | MapStruct-маппер для health DTO. |
| `JwtAuthFilterTest` | 5+ | `JwtAuthFilter`: корректный токен → аутентификация установлена; истёкший токен → 401; отсутствующий заголовок → пустой SecurityContext. |
| `RestAccessDeniedHandlerTest` | 2+ | Обработчик 403: корректный JSON-ответ с errorCode. |
| `RestAuthenticationEntryPointTest` | 2+ | Обработчик 401: корректный JSON-ответ для неаутентифицированных запросов. |
| `UserPrincipalTest` | 3+ | `UserPrincipal` реализация `UserDetails`: getAuthorities() возвращает роль, isEnabled() отражает статус активации. |
| `MurmurHash3Test` | 5+ | Хэш-функция для бакетинга: детерминированность (один и тот же input → один и тот же output), равномерность распределения по диапазону [0, 100). |
| `HashUtilTest` | 3+ | Утилиты хеширования (BCrypt-обёртка): encode, matches. |
| `JwtUtilTest` | 5+ | JWT генерация/валидация: `generateAccessToken`, `generateRefreshToken`, `extractEmail`, `isTokenValid` (живой/истёкший/повреждённый). |
| `AdminBootstrapTest` | 2+ | `AdminBootstrap`: создание при отсутствии, пропуск при существующем пользователе. |
| `InviteStatusConverterTest` | 2+ | JPA-конвертер `InviteStatus`: корректное преобразование enum → String и обратно. |
| `InviteTokenTest` | 3+ | Поведение `InviteToken`: isExpired(), isAccepted(). |
| `RefreshTokenTest` | 2+ | Поведение `RefreshToken`: isExpired(). |
| `UserMapperTest` | 3+ | MapStruct-маппер пользователей: User → UserResponse. |
| `InviteTokenSchedulerTest` | 2+ | `@Scheduled`-метод: вызывает репозиторий для удаления просроченных инвайтов. |
| `OpenApiConfigTest` | 2+ | Конфигурация SpringDoc: `OpenAPI` bean содержит title, version, SecurityScheme. |
| `WebConfigTest` | 2+ | Конфигурация CORS и `ObjectMapper`: non_null inclusion, даты не как timestamp. |

---

### 3.5 E2E-интеграционные тесты (9 классов, 161 тест)

E2E-тесты запускают полноценный Spring-контекст с реальной PostgreSQL в Docker (Testcontainers). Тесты отправляют HTTP-запросы через реальный `TestRestTemplate` и проверяют реальные HTTP-ответы.

#### Инфраструктура E2E

Базовый класс `BaseIntegrationTest` настраивает:

```java
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Testcontainers
@ActiveProfiles("test")
```

- `PostgreSQLContainer` (образ `postgres:16-alpine`) стартует автоматически перед тестами, Liquibase накатывает миграции.
- Redis **отключён** в e2e-тестах (исключён через `@TestConfiguration` с `@ConditionalOnMissingBean`).
- `TestRestTemplate` использует `JdkClientHttpRequestFactory` для корректной поддержки PATCH-запросов и POST без тела.
- Каждый тест-класс создаёт своих пользователей и получает токены через `/auth/login`.

#### Список E2E-тестовых классов

| Тестовый класс | Количество тестов | Модуль | Описание |
|---|---|---|---|
| `ExperimentLifecycleE2eTest` | 50+ | experiment | Полный lifecycle через HTTP: все переходы статусов, ревью с APPROVE/REJECT, rollback при rejected, rework (REJECTED→DRAFT), pause/resume, complete с разными outcomes, архивирование. Блокировки: попытки неверных переходов возвращают 409. |
| `ApproverGroupE2eTest` | 23 | experiment | CRUD approver-групп через HTTP: создание, добавление/удаление участников, настройка minApprovals. Ревью с одобрением через группу. Негативные сценарии: попытка ревью без прав. |
| `DecisionE2eTest` | 15+ | decide | POST /decide с реальными экспериментами в БД: default (нет эксперимента), EXPERIMENT (таргетинг совпал), stickiness (один субъект всегда получает один вариант), таргетинг по атрибутам. |
| `ParticipationPolicyE2eTest` | 10+ | decide | GET/PUT /participation-policy: установка maxConcurrentExperiments и cooldownSeconds, проверка применения политики при вызовах /decide. |
| `EventE2eTest` | 15+ | event | POST /events: accepted-события, rejected (неизвестный тип), duplicate (повторный eventId), ретроактивная attribution (события до exposure). Batch с большим количеством событий. |
| `EventTypeE2eTest` | 10+ | event | CRUD /event-types: создание, получение, конфликт при дубликате key (409 с EVT_001), 404 для несуществующего (EVT_002). |
| `FeatureFlagE2eTest` | 15+ | flag | CRUD /flags: создание, получение, обновление defaultValue, деактивация, 404 для несуществующего. Проверка, что /decide возвращает обновлённое defaultValue после изменения флага. |
| `MetricE2eTest` | 10+ | metric | CRUD /metrics: создание метрик трёх типов (count, ratio, average), получение, обновление, удаление. Проверка aggregation JSONB. |
| `ReportE2eTest` | 15+ | report | GET /experiments/{id}/report: отчёт с данными, пустой отчёт (нет событий), фильтрация по from/to, разбивка по вариантам, проверка расчёта метрик. |

---

### 3.6 Примеры негативных тестов

| Сценарий | Тестовый класс | Метод / Описание |
|---|---|---|
| Неизвестный тип события → REJECTED | `EventServiceTest` | `shouldRejectEventWithUnknownEventType` |
| Дубликат события → DUPLICATE | `EventServiceTest` | `shouldDeduplicateEventWithSameId` |
| Отсутствие required fields → REJECTED | `EventServiceTest` | `shouldRejectEventMissingRequiredFields` |
| Запуск без одобрений → 409 CONFLICT | `ExperimentLifecycleServiceTest` | `shouldFailToStartWithoutApproval` |
| Недопустимый переход статуса → InvalidTransitionException | `ExperimentLifecycleServiceTest` | `shouldNotAllowDirectArchive` |
| Два контрольных варианта → INVALID_VARIANTS | `ExperimentValidationServiceTest` | `shouldFailWithTwoControlVariants` |
| Сумма весов != 100 → INVALID_VARIANTS | `ExperimentValidationServiceTest` | `shouldFailWhenWeightsSumIsNotHundred` |
| Пользователь вне таргетинга → DEFAULT | `DecisionServiceTest` | `shouldReturnDefaultForNonMatchingAttributes` |
| Login с неверным паролем → 401 | `AuthServiceTest` | `shouldFailLoginWithWrongPassword` |
| CRUD несуществующей сущности → NOT_FOUND | Все сервисные тесты | `shouldThrowNotFoundWhenExperimentDoesNotExist` и аналоги |
| Дубликат флага → CONFLICT | `FeatureFlagServiceTest` | `shouldThrowConflictWhenFlagKeyAlreadyExists` |
| Дубликат типа события → EVENT_TYPE_ALREADY_EXISTS | `EventTypeServiceTest` | `shouldThrowWhenEventKeyAlreadyExists` |
| Дедупликация уведомлений | `NotificationDispatchServiceTest` | `shouldDeduplicateNotificationWithSameFingerprint` |
| Rate limit превышен → уведомление не отправлено | `NotificationDispatchServiceTest` | `shouldNotSendWhenRateLimitExceeded` |
| Принятие инвайта с истёкшим токеном → 400 | `InviteServiceTest` | `shouldRejectExpiredInviteToken` |
| Guardrail срабатывает → эксперимент PAUSED | `GuardrailEnforcementServiceTest` | `shouldPauseExperimentWhenThresholdExceeded` |

---

## 4. Покрытие по модулям

| Модуль | Instructions | Branches | Примечание |
|---|---|---|---|
| `experiment.service` | 99% | 96% | Полное покрытие lifecycle и валидации |
| `decide.service` | 99% | 97% | Полное покрытие вариантов решений |
| `iam.service` | 99% | 100% | Auth, User, Invite полностью покрыты |
| `flag.service` | 100% | 100% | Полное покрытие |
| `event.service` | 95% | 86% | Частичное покрытие edge-cases по required fields |
| `metric.service` | 95% | 95% | CRUD и расчёты покрыты |
| `report.service` | 100% | 100% | Полное покрытие |
| `dsl.evaluator` | 96% | 87% | Частичное покрытие сложных вложенных условий |
| `dsl.parser` | 90% | 94% | Редкие синтаксические случаи не покрыты |
| `dsl.model` | 100% | 97% | Почти полное покрытие AST-узлов |
| `notification.service` | 87% | 66% | Частичное покрытие ветвлений rate limiting |
| `notification.channel` | 99% | 66% | Channel senders — реальные вызовы не тестируются |
| `learning.service` | 79% | 52% | FindSimilar — сложные алгоритмы сходства частично покрыты |
| `insight.service` | 90% | 80% | Data quality, segmentation, CSV export покрыты |
| `exception.handler` | 100% | 100% | Все типы исключений покрыты |
| `iam.security` | 95% | 85% | JWT filter, entry point, access denied handler |
| `common.infrastructure` | 98% | 92% | Health, probes, validators |

**Суммарное покрытие: 93% instructions / 84% branches**

---

## 5. Ограничения тестирования

| Ограничение | Подробности |
|---|---|
| **Redis отключён в slice-тестах** | `RedisAutoConfiguration` исключена в `@WebMvcTest` и e2e-тестах. Кэш-слой (`@Cacheable`, `@CacheEvict`) не тестируется интеграционно. В production Redis работает штатно. |
| **Channel senders — stub-реализации** | `TelegramChannelSender`, `SlackChannelSender`, `EmailChannelSender` тестируются как заглушки (логирование вместо реальных HTTP-вызовов). Реальная доставка уведомлений не верифицируется. |
| **Learning module — 79% coverage** | Алгоритм поиска похожих экспериментов (`FindSimilar` по сочетанию нескольких критериев) имеет частичное покрытие ветвлений (52%). |
| **DataRetentionService — минимальное покрытие** | `@Scheduled`-метод (`cron = "0 0 3 * * *"`) не покрыт unit-тестами. Поведение верифицируется косвенно через репозитории. |
| **E2E-тесты требуют Docker** | Testcontainers автоматически запускает `PostgreSQLContainer`. Без запущенного Docker E2E-тесты пропускаются или падают с `DockerClientException`. |
| **Нет нагрузочного тестирования** | Поведение под высокой нагрузкой (1000+ RPS на /decide) не верифицировано. Virtual threads улучшают throughput, но конкретные лимиты не определены. |
| **Testcontainers DNS на macOS** | На некоторых конфигурациях macOS (с VPN или нестандартными DNS) Testcontainers может не резолвить имя контейнера. Решение: отключить VPN или прокси перед запуском тестов. |
| **Mail уведомления** | Email-канал требует реальный SMTP-сервер. В тестах используется заглушка. |
| **Guardrail scheduler не тестируется end-to-end в unit-тестах** | `@Scheduled`-метод `GuardrailEnforcementService` вызывается напрямую в unit-тестах (не через планировщик). |
