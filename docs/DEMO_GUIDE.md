# Halcyon A/B Platform — Demo Guide

Порядок запросов для демонстрации платформы. Каждый шаг описывает метод+путь, тело запроса, ожидаемый ответ и что он показывает.

> **Перед началом:** `docker compose up -d --build`, дождаться готовности (~90 сек), затем выполнить шаги в указанном порядке.

---

## Блок 0 — Аутентификация

### 0.1 Admin — Login
```
POST /auth/login
{ "email": "admin@lotty.iternal", "password": "lotty_hard_pass_1" }
```
**Ожидание:** `200 OK` → `{ "accessToken": "...", "refreshToken": "..." }`
**Сохранить:** `ADMIN_TOKEN = accessToken`, `ADMIN_REFRESH_TOKEN = refreshToken`
**Что показывает:** JWT-аутентификация. Все защищённые эндпоинты требуют `Authorization: Bearer <token>`.

### 0.2 Refresh Token
```
POST /auth/refresh
{ "refreshToken": "{{ADMIN_REFRESH_TOKEN}}" }
```
**Ожидание:** `200 OK` → `{ "accessToken": "...", "refreshToken": "..." }` (новая пара токенов)
**Сохранить:** обновить `ADMIN_TOKEN` и `ADMIN_REFRESH_TOKEN`
**Что показывает:** Ротация токенов — старый refresh-токен инвалидируется, выдаётся новый.

---

## Блок 1 — Создание пользователей (Setup)

### 1.1 Create Alice (Experimenter)
```
POST /users
Authorization: Bearer {{ADMIN_TOKEN}}
{ "fullName": "Alice Experimenter", "email": "alice@lotty.local", "role": "EXPERIMENTER" }
```
**Ожидание:** `201 Created` → `{ "userId": "...", "inviteToken": "...", "note": "..." }`
**Сохранить:** `ALICE_INVITE_TOKEN`, `EXPERIMENTER_ID`
**Что показывает:** Только ADMIN может создавать пользователей. Ответ содержит одноразовый invite-токен.

### 1.2 Create Bob (Approver)
```
POST /users
Authorization: Bearer {{ADMIN_TOKEN}}
{ "fullName": "Bob Approver", "email": "bob@lotty.local", "role": "APPROVER" }
```
**Ожидание:** `201 Created` → `{ "userId": "...", "inviteToken": "..." }`
**Сохранить:** `BOB_INVITE_TOKEN`, `APPROVER_ID`

### 1.3 Create Charlie (Viewer)
```
POST /users
Authorization: Bearer {{ADMIN_TOKEN}}
{ "fullName": "Charlie Viewer", "email": "charlie@lotty.local", "role": "VIEWER" }
```
**Ожидание:** `201 Created`
**Сохранить:** `CHARLIE_INVITE_TOKEN`

### 1.4 Alice — Accept Invite
```
POST /invites/accept
{ "inviteToken": "{{ALICE_INVITE_TOKEN}}", "password": "alice123" }
```
**Ожидание:** `200 OK` → `{ "accessToken": "...", "refreshToken": "..." }`
**Сохранить:** `EXPERIMENTER_TOKEN`
**Что показывает:** Invite-flow: пользователь активирует аккаунт через одноразовый токен и сразу получает JWT.

### 1.5 Bob — Accept Invite
```
POST /invites/accept
{ "inviteToken": "{{BOB_INVITE_TOKEN}}", "password": "bobpass123" }
```
**Ожидание:** `200 OK`
**Сохранить:** `APPROVER_TOKEN`

### 1.6 Charlie — Accept Invite
```
POST /invites/accept
{ "inviteToken": "{{CHARLIE_INVITE_TOKEN}}", "password": "charlie123" }
```
**Ожидание:** `200 OK`
**Сохранить:** `VIEWER_TOKEN`

---

## Блок 2 — Feature Flags (Setup)

### 2.1 Create btn_color flag
```
POST /flags
Authorization: Bearer {{ADMIN_TOKEN}}
{ "flagKey": "btn_color", "valueType": "STRING", "defaultValue": "green", "description": "CTA button color" }
```
**Ожидание:** `201 Created` → `{ "id": "...", "flagKey": "btn_color", "valueType": "STRING", "defaultValue": "green" }`
**Что показывает:** Feature-флаг — основа A/B-эксперимента. `defaultValue` возвращается, если пользователь не попадает в эксперимент.

### 2.2 Create standalone_flag
```
POST /flags
Authorization: Bearer {{ADMIN_TOKEN}}
{ "flagKey": "standalone_flag", "valueType": "STRING", "defaultValue": "enabled", "description": "Standalone flag without experiment" }
```
**Ожидание:** `201 Created`
**Что показывает:** Флаг без эксперимента — `/decide` вернёт `reason: "DEFAULT"`.

### 2.3 Create search_algo flag
```
POST /flags
Authorization: Bearer {{ADMIN_TOKEN}}
{ "flagKey": "search_algo", "valueType": "STRING", "defaultValue": "v1", "description": "Search algorithm version" }
```
**Ожидание:** `201 Created`

---

## Блок 3 — Event Types (Setup)

### 3.1 Create exposure event type
```
POST /event-types
Authorization: Bearer {{ADMIN_TOKEN}}
{ "eventKey": "exposure", "name": "Experiment Exposure", "description": "User was exposed to a variant", "requiresExposure": false }
```
**Ожидание:** `201 Created`
**Что показывает:** Системный тип события. Exposure — точка входа пользователя в эксперимент; все последующие события получают `exposureConfirmed=true`.

### 3.2 Create click event type
```
POST /event-types
Authorization: Bearer {{ADMIN_TOKEN}}
{ "eventKey": "click", "name": "Button Click", "description": "User clicked the CTA button", "requiresExposure": true }
```
**Ожидание:** `201 Created`
**Что показывает:** `requiresExposure: true` — событие атрибутируется к эксперименту только при наличии exposure.

### 3.3 Create error event type
```
POST /event-types
Authorization: Bearer {{ADMIN_TOKEN}}
{ "eventKey": "error", "name": "Error Occurred", "description": "Application error", "requiresExposure": false }
```
**Ожидание:** `201 Created`

### 3.4 Create purchase event type (с обязательным полем)
```
POST /event-types
Authorization: Bearer {{ADMIN_TOKEN}}
{
  "eventKey": "purchase",
  "name": "Purchase",
  "description": "User completed a purchase",
  "requiredFields": [{"name": "amount"}],
  "requiresExposure": true
}
```
**Ожидание:** `201 Created`
**Что показывает:** `requiredFields` — валидация схемы события. При отсутствии поля `amount` событие будет отклонено.

---

## Блок 4 — Метрики (Setup)

### 4.1 Create click_rate metric
```
POST /metrics
Authorization: Bearer {{ADMIN_TOKEN}}
{
  "metricKey": "click_rate",
  "name": "Click Rate",
  "description": "Rate of button clicks",
  "aggregation": { "type": "count", "event": "click" },
  "requiresExposure": true
}
```
**Ожидание:** `201 Created`
**Что показывает:** Метрика типа `count` — количество события `click`, приведённое к экспозиции.

### 4.2 Create error_count metric
```
POST /metrics
Authorization: Bearer {{ADMIN_TOKEN}}
{
  "metricKey": "error_count",
  "name": "Error Count",
  "description": "Number of errors",
  "aggregation": { "type": "count", "event": "error" },
  "requiresExposure": false
}
```
**Ожидание:** `201 Created`
**Что показывает:** Guardrail-метрика. При превышении порога эксперимент автоматически паузируется.

### 4.3 Create avg_purchase metric
```
POST /metrics
Authorization: Bearer {{ADMIN_TOKEN}}
{
  "metricKey": "avg_purchase",
  "name": "Avg Purchase Value",
  "description": "Average purchase amount",
  "aggregation": { "type": "average", "event": "purchase", "field": "amount" },
  "requiresExposure": true
}
```
**Ожидание:** `201 Created`
**Что показывает:** Метрика типа `average` — среднее значение числового поля из properties события.

---

## Блок 5 — Approver Groups (Setup)

### 5.1 Create Alice's Approver Group
```
PUT /approver-groups/{{EXPERIMENTER_ID}}
Authorization: Bearer {{ADMIN_TOKEN}}
{ "approverIds": ["{{APPROVER_ID}}"], "minApprovals": 1 }
```
**Ожидание:** `200 OK` → `{ "experimenterId": "...", "approverIds": [...], "minApprovals": 1 }`
**Что показывает:** Политика ревью. Bob может одобрять эксперименты Alice; один апрув достаточен для перехода в APPROVED.

---

## Блок 6 — Notification Channels & Rules (Setup)

### 6.1 Create Slack Channel
```
POST /notification-channels
Authorization: Bearer {{ADMIN_TOKEN}}
{
  "name": "Slack #experiments",
  "channelType": "SLACK",
  "config": "{\"webhookUrl\":\"https://hooks.slack.com/services/demo/webhook\"}"
}
```
**Ожидание:** `201 Created` → `{ "id": "...", "name": "Slack #experiments", "channelType": "SLACK" }`
**Сохранить:** `CHANNEL_ID`
**Что показывает:** Канал уведомлений (stub-отправитель, пишет в лог). `config` — JSON-строка с настройками канала.

### 6.2 Create Lifecycle Rule
```
POST /notification-rules
Authorization: Bearer {{ADMIN_TOKEN}}
{
  "name": "Experiment Started Alerts",
  "sourceType": "ALL",
  "eventType": "EXPERIMENT_STARTED",
  "channelId": "{{CHANNEL_ID}}",
  "rateLimitCount": 100,
  "rateLimitWindowSeconds": 3600,
  "dedupWindowSeconds": 60
}
```
**Ожидание:** `201 Created`
**Что показывает:** Правило уведомлений: при старте любого эксперимента отправить в Slack. Дедупликация 60 сек, rate-limit 100/час.

---

## Блок 7 — Эксперименты (Setup)

### 7.1 Create MAIN Experiment (btn_color, с таргетингом)
```
POST /experiments
Authorization: Bearer {{EXPERIMENTER_TOKEN}}
{
  "name": "Button Color Test",
  "description": "A/B test for CTA button color on iOS users",
  "flagKey": "btn_color",
  "trafficPercentage": 1.0,
  "targetingRules": { "attribute": "platform", "operator": "==", "value": "ios" },
  "variants": [
    { "variantKey": "blue", "value": "blue", "weight": 0.5, "isControl": false },
    { "variantKey": "red",  "value": "red",  "weight": 0.5, "isControl": true  }
  ],
  "metrics": [
    { "metricKey": "click_rate",   "isPrimary": true  },
    { "metricKey": "error_count",  "isPrimary": false },
    { "metricKey": "avg_purchase", "isPrimary": false }
  ],
  "guardrails": [
    { "metricKey": "error_count", "threshold": 5, "windowSeconds": 3600, "action": "PAUSE" }
  ]
}
```
**Ожидание:** `200 OK` → `{ "id": "...", "status": "DRAFT", "variants": [...] }`
**Сохранить:** `MAIN_EXP_ID`, `VARIANT_BLUE_ID`, `VARIANT_RED_ID`
**Что показывает:** DSL-таргетинг (только iOS), 50/50 split, 3 метрики, guardrail на ошибки.

### 7.2 Submit MAIN for Review
```
POST /experiments/{{MAIN_EXP_ID}}/submit-review
Authorization: Bearer {{EXPERIMENTER_TOKEN}}
```
**Ожидание:** `200 OK` → `{ "status": "IN_REVIEW" }`
**Что показывает:** DRAFT → IN_REVIEW. Эксперимент ждёт одобрения от approver-группы.

### 7.3 Approve MAIN (Bob)
```
POST /experiments/{{MAIN_EXP_ID}}/review
Authorization: Bearer {{APPROVER_TOKEN}}
{ "decision": "APPROVED", "comment": "Looks good, all metrics configured correctly" }
```
**Ожидание:** `200 OK` → `{ "status": "APPROVED" }`
**Что показывает:** IN_REVIEW → APPROVED. Только Bob (из approver-группы Alice) может одобрить.

### 7.4 Start MAIN
```
POST /experiments/{{MAIN_EXP_ID}}/start
Authorization: Bearer {{EXPERIMENTER_TOKEN}}
```
**Ожидание:** `200 OK` → `{ "status": "RUNNING" }`
**Что показывает:** APPROVED → RUNNING. Эксперимент начинает влиять на решения `/decide`.

### 7.5 Create DRAFT Experiment (search_algo)
```
POST /experiments
Authorization: Bearer {{EXPERIMENTER_TOKEN}}
{
  "name": "Search Algorithm Test",
  "flagKey": "search_algo",
  "trafficPercentage": 1.0,
  "variants": [
    { "variantKey": "v2",      "value": "v2", "weight": 0.5, "isControl": false },
    { "variantKey": "control", "value": "v1", "weight": 0.5, "isControl": true  }
  ],
  "metrics": [{ "metricKey": "click_rate", "isPrimary": true }]
}
```
**Ожидание:** `200 OK` → `{ "status": "DRAFT" }`
**Сохранить:** `DRAFT_EXP_ID`
**Что показывает:** Второй эксперимент для демонстрации lifecycle-блока (B3).

### 7.6 Create B3 Lifecycle Experiment
```
POST /experiments
Authorization: Bearer {{EXPERIMENTER_TOKEN}}
{
  "name": "B3 Lifecycle Demo",
  "flagKey": "search_algo",
  "trafficPercentage": 1.0,
  "variants": [
    { "variantKey": "algo_b",  "value": "v2", "weight": 0.5, "isControl": false },
    { "variantKey": "control", "value": "v1", "weight": 0.5, "isControl": true  }
  ],
  "metrics": [{ "metricKey": "click_rate", "isPrimary": true }]
}
```
**Ожидание:** `200 OK` → `{ "status": "DRAFT" }`
**Сохранить:** `B3_EXP_ID`

---

## B1 — Health & Readiness

### B1-1 Liveness
```
GET /health
```
**Ожидание:** `200 OK` → `{ "status": "UP", "components": { ... } }`
**Что показывает:** Spring Boot Actuator liveness probe — приложение живо.

### B1-2 Readiness
```
GET /ready
```
**Ожидание:** `200 OK` → `{ "status": "UP", "components": { "db": { "status": "UP" }, ... } }`
**Что показывает:** Readiness probe — БД и Redis доступны, платформа готова принимать трафик.

---

## B2 — Decisions (Вычисление вариантов)

### B2-1 Default без эксперимента
```
POST /decide
{ "subjectId": "user-no-exp", "flagKeys": ["standalone_flag"], "attributes": {} }
```
**Ожидание:** `200 OK` → `{ "decisions": { "standalone_flag": { "value": "enabled", "reason": "DEFAULT" } } }`
**Что показывает:** Флаг без активного эксперимента — всегда возвращает defaultValue.

### B2-2 Таргетинг — пользователь не проходит (android)
```
POST /decide
{ "subjectId": "user-android", "flagKeys": ["btn_color"], "attributes": { "platform": "android" } }
```
**Ожидание:** `200 OK` → `{ "decisions": { "btn_color": { "value": "green", "reason": "DEFAULT" } } }`
**Что показывает:** DSL-таргетинг `platform == "ios"` — android-пользователь не попадает в эксперимент.

### B2-3 Таргетинг — пользователь в эксперименте (ios)
```
POST /decide
{ "subjectId": "user-ios-42", "flagKeys": ["btn_color"], "attributes": { "platform": "ios" } }
```
**Ожидание:** `200 OK` → `{ "decisions": { "btn_color": { "value": "blue"|"red", "reason": "EXPERIMENT", "experimentId": "...", "variantKey": "...", "decisionId": "..." } } }`
**Сохранить:** `DEMO_DECISION_ID = decisions.btn_color.decisionId`
**Что показывает:** iOS-пользователь проходит таргетинг и попадает в вариант. `decisionId` связывает решение с последующими событиями.

### B2-4 Детерминизм (тот же пользователь — тот же вариант)
```
POST /decide  (3 раза с одинаковым subjectId)
{ "subjectId": "user-ios-42", "flagKeys": ["btn_color"], "attributes": { "platform": "ios" } }
```
**Ожидание:** `200 OK` → одинаковый `value` во всех трёх ответах
**Что показывает:** MurmurHash3 детерминирован — один пользователь всегда получает один вариант.

### B2-5 Распределение по весам
```
POST /decide  (разные subjectId: weight-test-1..20)
{ "subjectId": "weight-test-N", "flagKeys": ["btn_color"], "attributes": { "platform": "ios" } }
```
**Ожидание:** ~10 blue, ~10 red из 20 запросов
**Что показывает:** Равномерное 50/50 распределение по весам вариантов.

---

## B3 — Experiment Lifecycle (Управление жизненным циклом)

### B3-3 Нельзя запустить без одобрения (DRAFT → RUNNING, 409)
```
POST /experiments/{{B3_EXP_ID}}/start
Authorization: Bearer {{EXPERIMENTER_TOKEN}}
```
**Ожидание:** `409 Conflict` → `{ "errorCode": "TRANSITION_NOT_ALLOWED" }`
**Что показывает:** Конечный автомат состояний: переход DRAFT → RUNNING запрещён, нужен APPROVED.

### B3-5 Viewer не может ревьювить (403)
```
POST /experiments/{{B3_EXP_ID}}/review
Authorization: Bearer {{VIEWER_TOKEN}}
{ "decision": "APPROVED" }
```
**Ожидание:** `403 Forbidden`
**Что показывает:** RBAC + approver-group: только назначенный approver (Bob) имеет право ревьювить.

### B3-1 DRAFT → IN_REVIEW
```
POST /experiments/{{B3_EXP_ID}}/submit-review
Authorization: Bearer {{EXPERIMENTER_TOKEN}}
```
**Ожидание:** `200 OK` → `{ "status": "IN_REVIEW" }`

### B3-2 Bob одобряет (IN_REVIEW → APPROVED)
```
POST /experiments/{{B3_EXP_ID}}/review
Authorization: Bearer {{APPROVER_TOKEN}}
{ "decision": "APPROVED", "comment": "LGTM" }
```
**Ожидание:** `200 OK` → `{ "status": "APPROVED" }`

### B3-4 Start B3 (APPROVED → RUNNING)
```
POST /experiments/{{B3_EXP_ID}}/start
Authorization: Bearer {{EXPERIMENTER_TOKEN}}
```
**Ожидание:** `200 OK` → `{ "status": "RUNNING" }`

### B3-6 Нельзя архивировать RUNNING (409)
```
POST /experiments/{{MAIN_EXP_ID}}/archive
Authorization: Bearer {{ADMIN_TOKEN}}
```
**Ожидание:** `409 Conflict` → `{ "errorCode": "TRANSITION_NOT_ALLOWED" }`
**Что показывает:** RUNNING → ARCHIVE недопустим. Нужно сначала PAUSE → ARCHIVED (или COMPLETE).

### B3-7 Обновление эксперимента в DRAFT
```
PATCH /experiments/{{DRAFT_EXP_ID}}
Authorization: Bearer {{EXPERIMENTER_TOKEN}}
{ "description": "Updated: A/B test for improved search algorithm v2" }
```
**Ожидание:** `200 OK` → `{ "status": "DRAFT", "description": "Updated: ..." }`
**Что показывает:** Эксперимент редактируем только в статусах DRAFT / REJECTED. Все остальные статусы — read-only.

### B3-8 Rework: IN_REVIEW → REJECTED → DRAFT
```
# Шаг 1: отправить DRAFT_EXP на ревью
POST /experiments/{{DRAFT_EXP_ID}}/submit-review
Authorization: Bearer {{EXPERIMENTER_TOKEN}}
```
**Ожидание:** `200 OK` → `{ "status": "IN_REVIEW" }`

```
# Шаг 2: Bob отклоняет с замечаниями
POST /experiments/{{DRAFT_EXP_ID}}/review
Authorization: Bearer {{APPROVER_TOKEN}}
{ "decision": "CHANGES_REQUESTED", "comment": "Please add control variant description" }
```
**Ожидание:** `200 OK` → `{ "status": "REJECTED" }`

```
# Шаг 3: Experimenter отправляет на доработку
POST /experiments/{{DRAFT_EXP_ID}}/rework
Authorization: Bearer {{EXPERIMENTER_TOKEN}}
```
**Ожидание:** `200 OK` → `{ "status": "DRAFT" }`
**Что показывает:** Полный цикл ревью с отклонением. `CHANGES_REQUESTED` → `REJECTED`; `rework` возвращает в `DRAFT` для доработки.

### B3-9 Pause / Resume / Rollback
```
# Pause RUNNING experiment
POST /experiments/{{B3_EXP_ID}}/pause
Authorization: Bearer {{EXPERIMENTER_TOKEN}}
```
**Ожидание:** `200 OK` → `{ "status": "PAUSED" }`
**Что показывает:** Ручная пауза — трафик перестаёт распределяться по вариантам.

```
# Resume
POST /experiments/{{B3_EXP_ID}}/resume
Authorization: Bearer {{EXPERIMENTER_TOKEN}}
```
**Ожидание:** `200 OK` → `{ "status": "RUNNING" }`

```
# Rollback to control variant
POST /experiments/{{B3_EXP_ID}}/rollback
Authorization: Bearer {{EXPERIMENTER_TOKEN}}
```
**Ожидание:** `200 OK` → `{ "status": "ROLLBACK" }`
**Что показывает:** Rollback — все пользователи принудительно переводятся на контрольный вариант, не прерывая сбор данных.

---

## B4 — Events & Attribution (Сбор и атрибуция событий)

### B4-1 Неизвестный тип события → rejected
```
POST /events
{
  "events": [{
    "eventId": "<uuid>",
    "eventTypeKey": "nonexistent",
    "subjectId": "u1",
    "decisionId": "{{DEMO_DECISION_ID}}",
    "timestamp": "2026-01-01T00:00:00Z"
  }]
}
```
**Ожидание:** `200 OK` → `{ "accepted": 0, "rejected": 1, "errors": [{ "reason": "Unknown event type: nonexistent" }] }`
**Что показывает:** Batch-ingestion с валидацией типа события.

### B4-2 Отсутствует обязательное поле `amount` → rejected
```
POST /events
{
  "events": [{
    "eventId": "<uuid>",
    "eventTypeKey": "purchase",
    "subjectId": "u1",
    "decisionId": "{{DEMO_DECISION_ID}}",
    "timestamp": "2026-01-01T00:00:00Z",
    "properties": { "screen": "home" }
  }]
}
```
**Ожидание:** `200 OK` → `{ "rejected": 1, "errors": [{ "reason": "Missing required fields..." }] }`
**Что показывает:** Валидация `requiredFields` из схемы event type.

### B4-3 Первая exposure (accepted=1)
```
POST /events
{
  "events": [{
    "eventId": "<uuid>",
    "eventTypeKey": "exposure",
    "subjectId": "dup-u1",
    "decisionId": "{{DEMO_DECISION_ID}}",
    "timestamp": "2026-01-01T00:00:00Z"
  }]
}
```
**Ожидание:** `200 OK` → `{ "accepted": 1, "duplicates": 0, "rejected": 0 }`

### B4-4 Повторный eventId → дедупликация (duplicates=1)
```
POST /events  (тот же eventId, что в B4-3)
```
**Ожидание:** `200 OK` → `{ "accepted": 0, "duplicates": 1, "rejected": 0 }`
**Что показывает:** Идемпотентность: повторная отправка по `eventId` не создаёт дубль.

### B4-5 Out-of-order: сначала click (нет exposure)
```
POST /events
{
  "events": [{
    "eventId": "<uuid>",
    "eventTypeKey": "click",
    "subjectId": "ooo-user",
    "decisionId": "<new-decision-id>",
    "timestamp": "2026-01-01T00:00:00Z"
  }]
}
```
**Ожидание:** `200 OK` → `{ "accepted": 1 }` (событие сохранено с `exposureConfirmed=false`)

### B4-6 Out-of-order: exposure приходит позже (ретроактивное подтверждение)
```
POST /events
{
  "events": [{
    "eventId": "<uuid>",
    "eventTypeKey": "exposure",
    "subjectId": "ooo-user",
    "decisionId": "<same-decision-id>",
    "timestamp": "2026-01-01T00:00:00Z"
  }]
}
```
**Ожидание:** `200 OK` → `{ "accepted": 1 }` (click из B4-5 ретроактивно получает `exposureConfirmed=true`)
**Что показывает:** Ретроактивная атрибуция — late-arriving exposure задним числом подтверждает все события по тому же `decisionId`.

### B4-7 Purchase с properties
```
POST /events
{
  "events": [{
    "eventId": "<uuid>",
    "eventTypeKey": "purchase",
    "subjectId": "user-ios-42",
    "decisionId": "{{DEMO_DECISION_ID}}",
    "timestamp": "2026-01-01T00:00:00Z",
    "properties": { "amount": 99.99, "currency": "USD" }
  }]
}
```
**Ожидание:** `200 OK` → `{ "accepted": 1 }`

---

## B5 — Guardrails (Автоматическая защита)

### B5-1 Просмотр конфига guardrail
```
GET /experiments/{{MAIN_EXP_ID}}
Authorization: Bearer {{ADMIN_TOKEN}}
```
**Ожидание:** `200 OK` → `{ ..., "guardrails": [{ "metricKey": "error_count", "threshold": 5, "windowSeconds": 3600, "action": "PAUSE" }] }`
**Что показывает:** Guardrail настроен — при >5 ошибок за 60 мин эксперимент автопаузируется.

### B5-2 Отправить 6 error-событий (превышение порога)
```
POST /events  (6 раз)
{
  "events": [{
    "eventId": "<uuid>",
    "eventTypeKey": "error",
    "subjectId": "user-ios-42",
    "decisionId": "{{DEMO_DECISION_ID}}",
    "timestamp": "2026-01-01T00:00:00Z"
  }]
}
```
**Ожидание:** каждый раз `accepted: 1`
**Что показывает:** Пороговое значение превышено — guardrail сработает при следующей проверке (раз в ~60 сек).

### B5-3 Статус эксперимента после паузы (PAUSED)
```
GET /experiments/{{MAIN_EXP_ID}}
Authorization: Bearer {{ADMIN_TOKEN}}
```
**Ожидание:** `200 OK` → `{ "status": "PAUSED" }` (через ~60 сек после B5-2)
**Что показывает:** `GuardrailEnforcementService` (@Scheduled, каждые 60 сек) обнаружил нарушение и автоматически остановил эксперимент.

### B5-4 Аудит срабатывания
```
GET /experiments/{{MAIN_EXP_ID}}/guardrail-triggers
Authorization: Bearer {{ADMIN_TOKEN}}
```
**Ожидание:** `200 OK` → `[{ "metricKey": "error_count", "threshold": 5, "actualValue": 6, "action": "PAUSE", "triggeredAt": "..." }]`
**Что показывает:** Полный аудит — когда, какая метрика, какое значение, какое действие.

---

## B5-6 — Participation Policy (Контроль нагрузки)

### Set max 1 concurrent experiment
```
PUT /participation-policy
Authorization: Bearer {{ADMIN_TOKEN}}
{ "maxConcurrentExperiments": 1, "cooldownSeconds": 3600 }
```
**Ожидание:** `200 OK` → `{ "maxConcurrentExperiments": 1, "cooldownSeconds": 3600 }`

### Decide с 2 флагами (один попадает в эксперимент, второй — нет)
```
POST /decide
{ "subjectId": "busy-user-99", "flagKeys": ["btn_color", "search_algo"], "attributes": { "platform": "ios" } }
```
**Ожидание:** `200 OK` → один результат с `reason: "EXPERIMENT"`, другой с `reason: "DEFAULT"` (participation cap исчерпан)
**Что показывает:** Политика участия: пользователь не может одновременно быть в двух экспериментах.

---

## B6 — Reporting (Аналитика)

### Get Experiment Report
```
GET /experiments/{{MAIN_EXP_ID}}/report?from=2026-01-01T00:00:00Z&to=2026-12-31T23:59:59Z
Authorization: Bearer {{ADMIN_TOKEN}}
```
**Ожидание:** `200 OK` →
```json
{
  "experimentId": "...",
  "reportFrom": "2026-01-01T00:00:00Z",
  "reportTo": "2026-12-31T23:59:59Z",
  "variants": [
    {
      "variantKey": "blue",
      "metrics": { "click_rate": 1.0, "error_count": 3.0, "avg_purchase": 99.99 }
    },
    {
      "variantKey": "red",
      "metrics": { "click_rate": 0.0, "error_count": 3.0, "avg_purchase": 0.0 }
    }
  ]
}
```
**Что показывает:** Разбивка метрик по вариантам за выбранный период. Основа для принятия решения о победителе.

### Complete Experiment with Winner
```
POST /experiments/{{MAIN_EXP_ID}}/complete
Authorization: Bearer {{ADMIN_TOKEN}}
{
  "outcome": "ROLLOUT_WINNER",
  "winnerVariantId": "{{VARIANT_BLUE_ID}}",
  "comment": "Blue button gave +15% CTR without error degradation"
}
```
**Ожидание:** `200 OK` → `{ "status": "COMPLETED", "outcome": "ROLLOUT_WINNER", "winnerVariantId": "...", "outcomeComment": "..." }`
**Что показывает:** Завершение с исходом. `ROLLOUT_WINNER` означает, что синяя кнопка раскатывается на 100% пользователей.

---

## C7 — Notifications (Уведомления)

### List Notification Channels
```
GET /notification-channels
Authorization: Bearer {{ADMIN_TOKEN}}
```
**Ожидание:** `200 OK` → `[{ "id": "...", "name": "Slack #experiments", "channelType": "SLACK" }]`

### List Notification Rules
```
GET /notification-rules
Authorization: Bearer {{ADMIN_TOKEN}}
```
**Ожидание:** `200 OK` → `[{ "name": "Experiment Started Alerts", "eventType": "EXPERIMENT_STARTED", ... }]`

### Get Notification History
```
GET /notifications/history
Authorization: Bearer {{ADMIN_TOKEN}}
```
**Ожидание:** `200 OK` → `{ "content": [{ "eventType": "EXPERIMENT_STARTED", "status": "SENT", ... }], ... }`
**Что показывает:** Полный аудит всех отправленных уведомлений (статус SENT/FAILED/DEDUPLICATED/RATE_LIMITED).

### Get Experiment Notifications
```
GET /experiments/{{MAIN_EXP_ID}}/notifications
Authorization: Bearer {{ADMIN_TOKEN}}
```
**Ожидание:** `200 OK` → список уведомлений, связанных с экспериментом
**Что показывает:** Фильтрация истории по конкретному эксперименту.

---

## C9 — Learnings (База знаний)

### C9-1 Create Learning для MAIN (ROLLOUT)
```
POST /experiments/{{MAIN_EXP_ID}}/learning
Authorization: Bearer {{ADMIN_TOKEN}}
{
  "hypothesis": "Blue button increases CTR on iOS",
  "mainMetricKey": "click_rate",
  "result": "ROLLOUT",
  "outcomeSummary": "Blue button: CTR +15%, errors unchanged, avg purchase +5%",
  "tags": ["ui", "button", "color", "ios"],
  "links": [
    { "label": "Design doc", "url": "https://notion.so/halcyon/btn-color-design" }
  ],
  "notes": "Check on Android next quarter",
  "isComplete": false
}
```
**Ожидание:** `201 Created` →
```json
{
  "id": "...",
  "experimentId": "{{MAIN_EXP_ID}}",
  "hypothesis": "Blue button increases CTR on iOS",
  "mainMetricKey": "click_rate",
  "result": "ROLLOUT",
  "outcomeSummary": "Blue button: CTR +15%, errors unchanged, avg purchase +5%",
  "tags": ["ui", "button", "color", "ios"],
  "links": [{ "label": "Design doc", "url": "..." }],
  "notes": "Check on Android next quarter",
  "isComplete": false,
  "createdById": "...",
  "createdAt": "..."
}
```
**Что показывает:** Knowledge base — документирует исход и гипотезу каждого эксперимента. Поля `tags` и `links` — JSONB.

### C9-2 Create Learning для B3_EXP (NO_EFFECT — для демонстрации поиска)
```
POST /experiments/{{B3_EXP_ID}}/learning
Authorization: Bearer {{EXPERIMENTER_TOKEN}}
{
  "hypothesis": "New search algorithm improves click rate",
  "mainMetricKey": "click_rate",
  "result": "NO_EFFECT",
  "outcomeSummary": "Search v2 showed no statistically meaningful difference in click rate",
  "tags": ["search", "algorithm"],
  "notes": "Consider testing with longer window (7d instead of 3d)",
  "isComplete": false
}
```
**Ожидание:** `201 Created`
**Что показывает:** Результат `NO_EFFECT` — нейтральный исход. Используется ниже для фильтрации по result.

### C9-3 Invalid result enum → 400
```
POST /experiments/{{DRAFT_EXP_ID}}/learning
Authorization: Bearer {{EXPERIMENTER_TOKEN}}
{
  "hypothesis": "Test",
  "result": "INVALID_VALUE"
}
```
**Ожидание:** `400 Bad Request` → `{ "errorCode": "VALIDATION_ERROR", "details": { "result": "must be one of: ROLLOUT, ROLLBACK, NO_EFFECT" } }`
**Что показывает:** `@ValidEnum` валидация — защита от невалидных значений enum.

### C9-4 Get Learning by Experiment
```
GET /experiments/{{MAIN_EXP_ID}}/learning
Authorization: Bearer {{ADMIN_TOKEN}}
```
**Ожидание:** `200 OK` → объект learning для MAIN_EXP_ID
**Что показывает:** Прямой доступ к learning по эксперименту (1:1 связь).

### C9-5 Update Learning (добавить заметки + пометить завершённым)
```
PATCH /experiments/{{MAIN_EXP_ID}}/learning
Authorization: Bearer {{ADMIN_TOKEN}}
{
  "notes": "Confirmed on Android in Q2 2026 — +12% CTR",
  "isComplete": true
}
```
**Ожидание:** `200 OK` → learning с обновлёнными `notes` и `isComplete: true`
**Что показывает:** Partial update — только переданные поля обновляются, остальные не трогаются.

### C9-6 Update с полным набором полей
```
PATCH /experiments/{{B3_EXP_ID}}/learning
Authorization: Bearer {{EXPERIMENTER_TOKEN}}
{
  "outcomeSummary": "Revised: no effect on click, but avg session +8s",
  "result": "NO_EFFECT",
  "tags": ["search", "algorithm", "session-time"],
  "guardrailsSummary": "{\"triggered\": false, \"checks\": 12}",
  "isComplete": true
}
```
**Ожидание:** `200 OK` → обновлённый learning

### C9-7 Полнотекстовый поиск по hypothesis/notes/outcomeSummary/tags/experimentName
```
GET /learnings?q=button
Authorization: Bearer {{ADMIN_TOKEN}}
```
**Ожидание:** `200 OK` →
```json
[{
  "id": "...",
  "experimentId": "...",
  "flagKey": "btn_color",
  "experimentName": "Button Color Test",
  "hypothesis": "Blue button increases CTR on iOS",
  "result": "ROLLOUT",
  ...
}]
```
**Что показывает:** Case-insensitive поиск по 5 полям: hypothesis, outcomeSummary, notes, experiment name, tags. Ответ включает `flagKey` и `experimentName` — контекст эксперимента без отдельного запроса.

### C9-8 Поиск по notes
```
GET /learnings?q=android
Authorization: Bearer {{ADMIN_TOKEN}}
```
**Ожидание:** `200 OK` → MAIN learning (содержит "Android" в notes)
**Что показывает:** Поиск матчит по notes-полю.

### C9-8b Поиск по тегу
```
GET /learnings?q=ios
Authorization: Bearer {{ADMIN_TOKEN}}
```
**Ожидание:** `200 OK` → MAIN learning (тег "ios" в tags JSONB)
**Что показывает:** Теги тоже участвуют в полнотекстовом поиске (`tags::text LIKE '%ios%'`).

### C9-9 Фильтр по result=ROLLOUT
```
GET /learnings?result=ROLLOUT
Authorization: Bearer {{ADMIN_TOKEN}}
```
**Ожидание:** `200 OK` → только learnings с `result: "ROLLOUT"` (MAIN learning)
**Что показывает:** Enum-фильтр: отдельный от полнотекстового поиска.

### C9-10 Фильтр по result=NO_EFFECT
```
GET /learnings?result=NO_EFFECT
Authorization: Bearer {{ADMIN_TOKEN}}
```
**Ожидание:** `200 OK` → только B3 learning
**Что показывает:** Легко найти все неудачные/нейтральные эксперименты для ретроспективы.

### C9-11 Фильтр по mainMetricKey
```
GET /learnings?mainMetricKey=click_rate
Authorization: Bearer {{ADMIN_TOKEN}}
```
**Ожидание:** `200 OK` → оба learning (у обоих `mainMetricKey: "click_rate"`)
**Что показывает:** Поиск всех экспериментов, измерявших конкретную метрику.

### C9-12 Комбинированный фильтр: metricKey + result
```
GET /learnings?mainMetricKey=click_rate&result=ROLLOUT
Authorization: Bearer {{ADMIN_TOKEN}}
```
**Ожидание:** `200 OK` → только MAIN learning (`click_rate` + `ROLLOUT`)
**Что показывает:** Фильтры комбинируются через AND.

### C9-13 Комбинация полнотекстового поиска + фильтра
```
GET /learnings?q=algorithm&result=NO_EFFECT
Authorization: Bearer {{ADMIN_TOKEN}}
```
**Ожидание:** `200 OK` → только B3 learning
**Что показывает:** `q` и `result` работают вместе.

### C9-14 Фильтр по дате (from/to)
```
GET /learnings?from=2026-01-01T00:00:00Z&to=2026-12-31T23:59:59Z
Authorization: Bearer {{ADMIN_TOKEN}}
```
**Ожидание:** `200 OK` → все learnings в диапазоне
**Что показывает:** Временной фильтр по `createdAt`. Передаются ISO-8601 timestamps.

### C9-15 Фильтр по ownerId (только мои)
```
GET /learnings?ownerId={{EXPERIMENTER_ID}}
Authorization: Bearer {{ADMIN_TOKEN}}
```
**Ожидание:** `200 OK` → только learning, созданный Alice (B3_EXP learning)
**Что показывает:** Фильтрация по автору — experimenter видит только свои learnings.

### C9-15b Фильтр по flagKey
```
GET /learnings?flagKey=btn_color
Authorization: Bearer {{ADMIN_TOKEN}}
```
**Ожидание:** `200 OK` → только MAIN learning (флаг `btn_color`)
**Что показывает:** Поиск всех learnings по конкретному флагу — помогает найти все прошлые эксперименты на том же флаге перед запуском нового.

### C9-15c Комбо flagKey + result
```
GET /learnings?flagKey=btn_color&result=ROLLOUT
Authorization: Bearer {{ADMIN_TOKEN}}
```
**Ожидание:** `200 OK` → только MAIN learning
**Что показывает:** Фильтры flagKey и result работают вместе.

### C9-16 Пустой результат поиска
```
GET /learnings?q=xyzzy_nonexistent_keyword_12345
Authorization: Bearer {{ADMIN_TOKEN}}
```
**Ожидание:** `200 OK` → `[]`
**Что показывает:** Пустой список при отсутствии совпадений — не 404.

### C9-17 Find Similar Learnings
```
GET /experiments/{{MAIN_EXP_ID}}/similar-learnings
Authorization: Bearer {{ADMIN_TOKEN}}
```
**Ожидание:** `200 OK` →
```json
[{
  "learningId": "...",
  "experimentId": "{{B3_EXP_ID}}",
  "experimentName": "B3 Lifecycle Demo",
  "flagKey": "search_algo",
  "result": "NO_EFFECT",
  "outcomeSummary": "...",
  "mainMetricKey": "click_rate",
  "hadGuardrailTriggers": false,
  "similarityReason": "Same primary metric: click_rate",
  "completedAt": "..."
}]
```
**Что показывает:** Рекомендательная система — находит learnings с той же метрикой или флагом. Помогает не повторять уже проведённые эксперименты.

### C9-18 Get Change Log (история правок)
```
GET /experiments/{{MAIN_EXP_ID}}/learning/history
Authorization: Bearer {{ADMIN_TOKEN}}
```
**Ожидание:** `200 OK` →
```json
[
  {
    "id": "...",
    "learningId": "...",
    "changedById": "...",
    "changedAt": "...",
    "action": "UPDATE",
    "oldSnapshot": { "notes": "Check on Android next quarter", "isComplete": false },
    "newSnapshot": { "notes": "Confirmed on Android in Q2 2026 — +12% CTR", "isComplete": true }
  },
  {
    "action": "CREATE",
    "oldSnapshot": null,
    "newSnapshot": { "hypothesis": "Blue button increases CTR on iOS", ... }
  }
]
```
**Что показывает:** Полный аудит изменений — кто и когда редактировал learning, с diff старых и новых значений.

---

## C8 — Experiment Insights (Data Quality, Segmentation, Export)

### C8-1 Data Quality Dashboard
```
GET /experiments/{{MAIN_EXP_ID}}/insights/data-quality
Authorization: Bearer {{ADMIN_TOKEN}}
```
**Ожидание:** `200 OK` →
```json
{
  "totalEvents": 100,
  "acceptedEvents": 95,
  "rejectedEvents": 3,
  "duplicateEvents": 2,
  "rejectionRate": 0.03,
  "duplicateRate": 0.02,
  "attributionCompleteness": 0.85,
  "avgDeliveryLatencyMs": 120.5,
  "p95DeliveryLatencyMs": 340.2,
  "topRejectionReasons": [
    { "reason": "Decision not found", "count": 2 },
    { "reason": "Unknown event type", "count": 1 }
  ],
  "trafficSkew": [
    { "variantKey": "blue", "isControl": false, "expectedPercent": 50.00, "actualPercent": 52.00, "skewPercent": 2.00 },
    { "variantKey": "red", "isControl": true, "expectedPercent": 50.00, "actualPercent": 48.00, "skewPercent": 2.00 }
  ]
}
```
**Что показывает:** Дашборд качества данных: rejection/duplicate rate, полнота атрибуции (доля `exposureConfirmed=true`), latency доставки (avg + p95), перекос трафика по вариантам (actual vs expected из variant weights), top причины отклонения. Данные из таблицы `event_audit_log` (каждый ingestion attempt логируется).

### C8-2 Available Segmentation Keys
```
GET /experiments/{{MAIN_EXP_ID}}/insights/segments/keys
Authorization: Bearer {{ADMIN_TOKEN}}
```
**Ожидание:** `200 OK` → `["country", "platform", "version"]`
**Что показывает:** Обнаружение доступных ключей сегментации из JSONB-поля `properties` в таблице `events` через `jsonb_object_keys()`.

### C8-3 Segmented Report by Country
```
GET /experiments/{{MAIN_EXP_ID}}/insights/segments?key=country&from=2026-01-01T00:00:00Z&to=2026-12-31T23:59:59Z
Authorization: Bearer {{ADMIN_TOKEN}}
```
**Ожидание:** `200 OK` →
```json
{
  "experimentId": "...",
  "segmentKey": "country",
  "segments": [
    {
      "segmentValue": "US",
      "variants": [
        { "variantKey": "blue", "isControl": false, "metrics": { "click_rate": 0.12 } },
        { "variantKey": "red", "isControl": true, "metrics": { "click_rate": 0.08 } }
      ]
    },
    {
      "segmentValue": "DE",
      "variants": [...]
    }
  ]
}
```
**Что показывает:** Разбивка метрик по атрибутам событий (country, platform, version — из event `properties` JSONB) × вариантам. Позволяет увидеть, как эксперимент работает для разных аудиторий.

### C8-4 CSV Export
```
GET /experiments/{{MAIN_EXP_ID}}/report/export?from=2026-01-01T00:00:00Z&to=2026-12-31T23:59:59Z
Authorization: Bearer {{ADMIN_TOKEN}}
```
**Ожидание:** `200 OK`, `Content-Type: text/csv`, `Content-Disposition: attachment; filename="report-<uuid>.csv"`
```csv
variant_key,is_control,metric_key,value
blue,false,click_rate,0.234000
red,true,click_rate,0.312000
```
**Что показывает:** Экспорт отчёта в CSV-формате для загрузки во внешние инструменты (Excel, Google Sheets, Jupyter).

---

## Порядок выполнения (краткая шпаргалка)

```
0.1           Admin login → сохранить ADMIN_TOKEN + ADMIN_REFRESH_TOKEN
0.2           Refresh token (демо ротации)
1.1-1.3       Create users (Alice/Bob/Charlie)
1.4-1.6       Accept invites → get tokens
2.1-2.3       Create feature flags
3.1-3.4       Create event types
4.1-4.3       Create metrics
5.1           Create approver group
6.1-6.2       Create notification channel + rule
7.1-7.4       Create+Review+Start MAIN experiment   ← MAIN is now RUNNING
7.5-7.6       Create DRAFT + B3 experiments

B1-1,2        Health checks
B2-1..5       Decision demos (default / targeting miss / hit / determinism / distribution)
B3-3,5        Запрещённые переходы (409, 403)
B3-1,2,4      DRAFT → IN_REVIEW → APPROVED → RUNNING  (B3_EXP)
B3-6          RUNNING → ARCHIVE → 409
B3-7          PATCH experiment в DRAFT
B3-8          Rework: DRAFT → IN_REVIEW → REJECTED → DRAFT  (DRAFT_EXP)
B3-9          Pause → Resume → Rollback  (B3_EXP)
B4-1..7       Event ingestion + attribution (dedup, out-of-order, required fields)
B5-1          Просмотр конфига guardrail
B5-2          Отправить 6 error-событий (timestamps = NOW, pre-request script)
B5-3          Подождать ~60 сек → статус PAUSED
B5-4          Audit guardrail-triggers
B5-6          Participation policy (PUT + GET + decide с 2 флагами)
B6            Report + Complete с winner
C7            Notification history
C9-1,2        Create learnings (MAIN=ROLLOUT, B3=NO_EFFECT)
C9-3          Invalid enum → 400
C9-4          Get learning by experiment
C9-5,6        Update (partial patch + full patch + isComplete)
C9-7..16      Search: q, result, mainMetricKey, from/to, ownerId, combinations, empty
C9-17         Similar learnings (по флагу и метрике)
C9-18         Change log (история правок)
C8-1          Data quality dashboard
C8-2          Available segmentation keys
C8-3          Segmented report by country
C8-4          CSV export
```
