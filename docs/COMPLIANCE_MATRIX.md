# Матрица соответствия задание-критерий-реализация

Этот документ — прямая трассируемость от каждого критерия оценивания (criteria.md B1-B10 + FX)
до конкретных файлов, методов, curl-команд и тестовых данных.

**Соглашения:**
- `SRC` = `src/main/java/com/halcyon/platform/`
- `TEST` = `src/test/java/com/halcyon/platform/`
- Все curl-команды предполагают, что `$TOKEN` уже получен (см. RUNBOOK.md раздел 5)
- Все curl-команды выполняются после `docker compose up -d --build` и готовности `/ready`

---

## Обязательная часть (B1-B10)

### B1 — Запуск и воспроизводимость (10 баллов)

| ID задания | ID критерия | Проблема/риск | Где реализовано | Как проверяется | Какие данные нужны | Статус |
|---|---|---|---|---|---|---|
| D.4 | **B1-1** (2 балла) | Без явных предусловий жюри не знает, что нужно поднять до запуска | `docs/RUNBOOK.md` раздел 2 «Предусловия»; `docker-compose.yml` (healthchecks: postgres, redis, backend) | Открыть `docs/RUNBOOK.md`, убедиться, что перечислены: Docker 24+, свободные порты 80/5432/6379, отсутствие `.env`-файла (всё через defaults в docker-compose) | Только Docker Desktop / Docker Engine с compose plugin | Done |
| D.4 | **B1-2** (2 балла) | Без точных команд запуска жюри вынуждено угадывать | `docker-compose.yml` в корне; `docs/RUNBOOK.md` раздел 3 «Запуск» | `docker compose up -d --build` → `docker compose ps` → все 3 контейнера `(healthy)` | Docker Engine, Internet-доступ для pull образов (только при первом запуске) | Done |
| D.4 | **B1-3** (2 балла) | Скрытые ручные шаги делают запуск невоспроизводимым | `AdminBootstrap` (`SRC/iam/config/AdminBootstrap.java`) — создаёт admin автоматически при старте; Liquibase (`src/main/resources/db/changelog/`) — мигрирует БД автоматически | После `docker compose up -d --build` запустить: `curl -s -X POST http://localhost/auth/login -H 'Content-Type: application/json' -d '{"email":"admin@lotty.iternal","password":"lotty_hard_pass_1"}' \| jq .accessToken` — должен вернуть JWT без каких-либо ручных действий | Нет: всё автоматически | Done |
| D.4 | **B1-4** (2 балла) | Сервисы могут запуститься, но быть нерабочими (crash-loop, misconfiguration) | `docker-compose.yml` healthchecks для postgres (`pg_isready`), redis (`redis-cli ping`), backend (`curl /health`); зависимости `depends_on: condition: service_healthy` | `docker compose ps` — все 3 сервиса `(healthy)`. Затем `curl http://localhost/health` → 200, `curl http://localhost/ready` → 200 | Docker Compose | Done |
| D.4 | **B1-5** (2 балла) | Если happy-path не проходит, все остальные критерии под сомнением | Постман-коллекция (`docs/postman/`) — полный сквозной сценарий: flag → experiment (submit/approve/start) → decide → events → report | Импортировать коллекцию, выполнить папку **7. Setup: Experiments** и затем блоки **B2-B6**. Итоговый отчет показывает метрики. Также: `./gradlew test` — 944 тестов, 0 failures (требует Docker для E2E) | Docker Compose, Postman | Done |

---

### B2 — Feature Flags и выдача вариантов (10 баллов)

| ID задания | ID критерия | Проблема/риск | Где реализовано | Как проверяется | Какие данные нужны | Статус |
|---|---|---|---|---|---|---|
| 1.3 | **B2-1** (2 балла) | Без активного эксперимента система не должна придумывать варианты — только дефолт флага | `SRC/decide/service/DecisionService.java` метод `buildDefault()` — вызывается когда нет активного (`RUNNING`/`PAUSED`) эксперимента на флаге | `POST http://localhost/decide` body: `{"subjectId":"u-001","flagKeys":["btn_color"],"attributes":{}}` при флаге `btn_color` с `defaultValue="green"` и **без** запущенного эксперимента → ответ: `{"decisions":[{"flagKey":"btn_color","value":"green","reason":"DEFAULT","decisionId":"<uuid>","experimentId":null,"variantKey":null}]}` | Создать флаг: `POST /flags {"key":"btn_color","valueType":"STRING","defaultValue":"green","description":"Button color test"}`. Нет активного эксперимента. | Done |
| 2.7 | **B2-2** (2 балла) | Пользователь вне таргетинга не должен получать вариант — это нарушает чистоту статистики | `SRC/dsl/service/TargetingEngine.java` → `SRC/dsl/evaluator/TargetingEvaluator.java` → `DecisionService.evaluateTargeting()`. Если `evaluateTargeting()` возвращает `false`, вызывается `buildDefault()`. Отсутствующий атрибут = `false` | Эксперимент с `targetingRule`: `platform == "ios"`. Запрос с `"attributes":{"platform":"android"}` → ответ `reason: DEFAULT`. Запрос с `"attributes":{"platform":"ios"}` → ответ `reason: EXPERIMENT` | Создать эксперимент с `targetingRule: "platform == \"ios\""`, запустить его. Два запроса: один с `platform=android`, другой с `platform=ios`. | Done |
| 1.3 | **B2-3** (2 балла) | Применимый эксперимент должен возвращать значение конкретного варианта, а не дефолт | `SRC/decide/service/DecisionService.java` метод `buildFlagDecision()` — выбирает вариант через MurmurHash3, возвращает `ExperimentDecision` | `POST /decide` с `subjectId`, проходящим таргетинг и попадающим в аудиторию (traffic%) → ответ содержит `reason: EXPERIMENT`, `experimentId: <uuid>`, `variantKey: "blue"/"red"`, `value: "blue"/"red"` | Запущенный эксперимент с `trafficPercentage=100`, двумя вариантами (`blue`/`red`), без таргетинга (все проходят). `subjectId: "user-42"` | Done |
| 3.5.1 | **B2-4** (2 балла) | Нестабильный результат ломает аналитику и пользовательский опыт | `SRC/decide/service/DecisionService.java` + `SRC/decide/util/MurmurHash3.java` — бакет = `MurmurHash3(subjectId + experimentId) % 100`, детерминирован | 10 повторных `POST /decide` с одинаковым `subjectId` и конфигурацией → все ответы одинаковые. Тест: `DecisionServiceTest.shouldReturnSameVariantForSameSubject()`. Или команда: `for i in {1..10}; do curl -s -X POST http://localhost/decide -H 'Content-Type: application/json' -d '{"subjectId":"user-42","flagKeys":["btn_color"],"attributes":{}}' \| jq .decisions[0].variantKey; done` — все строки одинаковые | Запущенный эксперимент, один и тот же `subjectId="user-42"` | Done |
| 3.4 | **B2-5** (2 балла) | Несоответствие весам делает эксперимент статистически нечестным | `SRC/decide/service/DecisionService.java` — бакет из [0,100) сравнивается с накопленными весами вариантов | 100 запросов с разными `subjectId` (user-001..user-100) → подсчёт `blue`/`red` вариантов. При `weight=50`/`weight=50` ожидается ~50/50 (±10). Тест: `MurmurHash3Test.distributionIsUniform()`. Скрипт: `for i in $(seq 1 100); do curl -s -X POST http://localhost/decide -d "{\"subjectId\":\"user-$i\",\"flagKeys\":[\"btn_color\"],\"attributes\":{}}" -H 'Content-Type: application/json' \| jq -r .decisions[0].variantKey; done \| sort \| uniq -c` | Запущенный эксперимент с `weight=50`/`weight=50`. 100 разных `subjectId` | Done |

---

### B3 — Эксперименты: жизненный цикл и ревью (10 баллов)

| ID задания | ID критерия | Проблема/риск | Где реализовано | Как проверяется | Какие данные нужны | Статус |
|---|---|---|---|---|---|---|
| 2.4 | **B3-1** (2 балла) | Без отправки на ревью эксперимент «зависнет» в черновике навсегда | `SRC/experiment/service/ExperimentLifecycleService.java` метод `submitForReview()`: `assertTransition(IN_REVIEW)` → сохраняет статус `IN_REVIEW`, создаёт `ExperimentVersion` | `POST /experiments/{id}/submit-review` (без body) → ответ: `{"status":"IN_REVIEW","..."}`. Статус эксперимента в `GET /experiments/{id}` = `IN_REVIEW`. Тест: `ExperimentLifecycleServiceTest.shouldSubmitForReview()` | Эксперимент в статусе `DRAFT`, валидная конфигурация (≥1 вариант, сумма весов = trafficPercentage, 1 control вариант) | Done |
| 2.4 | **B3-2** (2 балла) | Эксперимент не должен запускаться без одобрения; процесс ревью должен приводить к `APPROVED` | `SRC/experiment/service/ExperimentLifecycleService.java` метод `review()` с `action=APPROVE`: считает одобрения через `ExperimentReviewRepository.countApprovals()`, если `>= minApprovals` → переводит в `APPROVED`. Для admin/approver без явной группы: fallback — сам admin является approver с порогом 1 | `POST /experiments/{id}/review` body `{"decision":"APPROVED","comment":"Выглядит хорошо"}` от пользователя с ролью ADMIN/APPROVER из группы → `GET /experiments/{id}` показывает `status: APPROVED`. Тест: `ExperimentLifecycleServiceTest.shouldApproveWhenThresholdReached()` | Эксперимент в `IN_REVIEW`. Approver-группа с `minApprovals=1`. Пользователь-approver в группе или admin (fallback) | Done |
| 2.4 | **B3-2** (2 балла) | Запуск без одобрений нарушает процесс безопасного ревью | `SRC/experiment/service/ExperimentLifecycleService.java` метод `start()`: `assertTransition(RUNNING)` — допустимо только из `APPROVED`. Из `DRAFT`/`IN_REVIEW` переход в `RUNNING` невозможен | `POST /experiments/{id}/start` для эксперимента в статусе `DRAFT` или `IN_REVIEW` → HTTP 409 с `errorCode: "INVALID_TRANSITION"`. Тест: `ExperimentLifecycleServiceTest.shouldNotAllowStartFromDraft()` | Эксперимент в статусе `DRAFT` или `IN_REVIEW` | Done |
| 2.5 | **B3-4** (2 балла) | Возможность выполнять произвольные переходы нарушает логику lifecycle | `SRC/experiment/enums/ExperimentStatus.java` метод `canTransitionTo()` — декларирует допустимые переходы; `ExperimentLifecycleService.assertTransition()` — выбрасывает `ConflictException(INVALID_TRANSITION)` при нарушении. **Полная карта переходов:** DRAFT→IN_REVIEW, IN_REVIEW→APPROVED/DRAFT/REJECTED, APPROVED→RUNNING, RUNNING→PAUSED/COMPLETED, PAUSED→RUNNING/COMPLETED, COMPLETED→ARCHIVED, REJECTED→DRAFT | Попытка `POST /experiments/{id}/resume` для `DRAFT` → 409. Попытка `POST /experiments/{id}/archive` для `RUNNING` → 409. Попытка `POST /experiments/{id}/complete` для `DRAFT` → 409. Тесты: `ExperimentLifecycleServiceTest.*InvalidTransition*` | Эксперименты в разных статусах | Done |
| 0.3 | **B3-5** (2 балла) | Неназначенный пользователь, влияющий на ревью, нарушает контроль доступа | `SRC/experiment/service/ExperimentLifecycleService.java` метод `validateReviewerPermission()`: проверяет, что reviewer является ADMIN или входит в approver-группу experimenera. Иначе — `AccessDeniedException` (→ HTTP 403). Fallback: если группа не настроена — только ADMIN может одобрять | `POST /experiments/{id}/review` от пользователя с ролью `VIEWER` → HTTP 403 с `{"errorCode":"ACCESS_DENIED"}`. `POST /experiments/{id}/review` от `EXPERIMENTER`, не состоящего в группе → HTTP 403. Тест: `ExperimentLifecycleServiceTest.shouldRejectReviewFromUnauthorizedUser()` | Пользователь с ролью VIEWER или EXPERIMENTER (не в approver-группе). Эксперимент в `IN_REVIEW`. | Done |

---

### B4 — События и атрибуция (10 баллов)

| ID задания | ID критерия | Проблема/риск | Где реализовано | Как проверяется | Какие данные нужны | Статус |
|---|---|---|---|---|---|---|
| 4.2 | **B4-1** (2 балла) | Событие с несуществующим `eventTypeKey` не должно попасть в аналитику и исказить метрики | `SRC/event/service/EventService.java` метод `ingestSingle()` → `eventTypeRepository.findByKey(eventTypeKey)`. Если не найден → статус `REJECTED` с причиной. `EventTypeService.java` хранит каталог активных типов | `POST /events` body: `{"events":[{"eventId":"<uuid>","eventTypeKey":"nonexistent_type","subjectId":"user-42","timestamp":"...","decisionId":"<uuid>"}]}` → ответ: `{"accepted":0,"duplicates":0,"rejected":1,"errors":[{"eventId":"...","reason":"EVENT_TYPE_NOT_FOUND"}]}`. Тест: `EventServiceTest.shouldRejectEventWithUnknownEventType()` | Создать несуществующий `eventTypeKey`. `decisionId` — любой UUID. | Done |
| 4.2 | **B4-2** (2 балла) | Неполное событие без обязательных полей не должно обрабатываться и портить данные | `SRC/event/service/EventService.java` метод `areValidRequiredFields()` — проверяет, что все `requiredFields` из `EventType.requiredFieldsJson` присутствуют in `event.properties`. Тип события с `requiredFields=["screen","buttonId"]` | `POST /events` c `eventTypeKey="click"` (у которого `requiredFields=["screen"]`) без поля `screen` в properties → `{"accepted":0,"rejected":1,"errors":[{"reason":"MISSING_REQUIRED_FIELDS"}]}`. Тест: `EventServiceTest.shouldRejectEventMissingRequiredFields()` | EventType `click` с `requiredFields=["screen"]`. Событие без `properties.screen` | Done |
| 4.3 | **B4-3** (2 балла) | Дублирующее событие (ретрай клиента) не должно считаться дважды — иначе метрики будут завышены | `SRC/event/domain/repository/EventRepository.java` метод `existsByEventId()` — проверяет уникальность `eventId` в таблице `events`. Если найден → `DUPLICATE` | Отправить `POST /events` с одним `eventId` дважды. Первый запрос: `{"accepted":1}`. Второй запрос: `{"accepted":0,"duplicates":1}`. Тест: `EventServiceTest.shouldDeduplicateEventWithSameId()` | Любой валидный `eventId` (UUID). Отправить тот же запрос дважды. | Done |
| 4.4 | **B4-4** (2 балла) | Экспозиция должна быть связана с `decision_id` — иначе атрибуция событий невозможна | `SRC/event/domain/model/Event.java` поле `decisionId UUID` — FK на `Decision`. `EventService.buildEvent()` сохраняет `decisionId` из запроса. `Decision` создаётся при каждом вызове `/decide` и имеет UUID | После `POST /decide` получить `decisionId`. Отправить `POST /events` с `eventTypeKey="exposure"`, `decisionId=<полученный>`. Затем `GET /experiments/{id}/report` — экспозиция приписана к варианту данного decision. Тест: `EventServiceTest.shouldLinkExposureToDecision()` | Запущенный эксперимент. `POST /decide` → взять `decisionId`. Отправить exposure с этим `decisionId`. | Done |
| 4.4.1 | **B4-5** (2 балла) | Конверсия без подтверждённой экспозиции не должна считаться — иначе метрики покажут ложный рост. Важный edge-case: события могут приходить не по порядку (конверсия раньше экспозиции) | `SRC/event/service/EventService.java` метод `buildEvent()`: если `EventType.requireExposure=true` — устанавливает `exposureConfirmed=false`. При получении exposure-события — `confirmExposureByDecisionId()` ретроактивно подтверждает все конверсии с тем же `decisionId`. **Механизм out-of-order:** `EventRepository.confirmExposureByDecisionId(decisionId)` обновляет `exposure_confirmed=true` у всех ранее пришедших событий с `require_exposure=true` | **Сценарий 1 (нормальный порядок):** Отправить click (requireExposure=true) до exposure → `exposureConfirmed=false`. Затем exposure → click автоматически `exposureConfirmed=true`. **Сценарий 2 (обратный порядок):** Отправить click сначала, затем exposure → click ретроактивно подтверждается. **В отчёте:** только `exposureConfirmed=true` события учитываются в метриках. Тест: `EventServiceTest.shouldRetroactivelyConfirmExposureForOutOfOrderEvents()` | EventType `click` с `requireExposure=true`. EventType `exposure` с `requireExposure=false`. Один `decisionId`. Отправить click → exposure (или наоборот). | Done |

---

### B5 — Устойчивость и safety-механики (10 баллов)

| ID задания | ID критерия | Проблема/риск | Где реализовано | Как проверяется | Какие данные нужны | Статус |
|---|---|---|---|---|---|---|
| 6.2 | **B5-1** (1 балл) | Guardrail без указанной метрики не может сработать — теряется смысл страховки | `SRC/experiment/domain/model/Guardrail.java` поле `metricKey String` (non-null). Хранится в таблице `guardrails` (Liquibase `002-experiment-schema.sql`). Сериализуется в `ExperimentResponse` через `ExperimentMapper` | `GET /experiments/{id}` → поле `guardrails[0].metricKey` содержит ключ метрики (например, `"error_rate"`). Создать эксперимент с `guardrails:[{"metricKey":"error_rate","threshold":0.1,"windowSeconds":300,"action":"PAUSE"}]` | Эксперимент с заданным guardrail | Done |
| 6.2 | **B5-2** (1 балл) | Guardrail без порога не имеет условия срабатывания | `SRC/experiment/domain/model/Guardrail.java` поле `threshold Double` (non-null). Хранится в таблице `guardrails`. | `GET /experiments/{id}` → поле `guardrails[0].threshold` = `0.1`. Аналогично B5-1. | Тот же эксперимент | Done |
| 6.3 | **B5-3** (2 балла) | Превышение порога без обнаружения означает, что guardrail бесполезен | `SRC/experiment/service/GuardrailEnforcementService.java` метод `checkAllGuardrails()` — `@Scheduled(fixedDelayString = "${guardrail.check.interval-ms:60000}")`. Метод `checkSingleGuardrail()`: вычисляет метрику через `MetricCalculationService.calculate()` за `windowSeconds`, сравнивает с `threshold` | Отправить события, превышающие порог: если `error_rate` guardrail с `threshold=0.1` и `windowSeconds=60`, отправить 100 error-событий за последнюю минуту. Затем дождаться следующего цикла проверки (или уменьшить `guardrail.check.interval-ms=5000` в application-test.yml). `GET /experiments/{id}/guardrail-triggers` → появилась запись. Тест: `GuardrailEnforcementServiceTest.shouldDetectThresholdExceeded()` | Запущенный эксперимент с guardrail `{metricKey:"error_rate", threshold:0.1, windowSeconds:300, action:"PAUSE"}`. События с высоким error_rate. | Done |
| 6.4 | **B5-4** (2 балла) | Обнаружение без действия не защищает продукт | `SRC/experiment/service/GuardrailEnforcementService.java` метод `triggerGuardrail()`: при `action=PAUSE` вызывает `experimentLifecycleService.pause()` → эксперимент переходит в `PAUSED`. При `action=ROLLBACK` — то же самое (бизнес-смысл: остановить выдачу экспериментального варианта; `GuardrailTrigger.action` сохраняет намерение ROLLBACK для аудита) | После срабатывания guardrail (B5-3): `GET /experiments/{id}` → `status: "PAUSED"`. `GET /experiments/{id}/guardrail-triggers` → запись с `action: "PAUSE"` или `"ROLLBACK"`. Тест: `GuardrailEnforcementServiceTest.shouldPauseExperimentWhenThresholdExceeded()` | Эксперимент в `RUNNING` с guardrail. События, превышающие порог. | Done |
| 6.5 | **B5-5** (2 балла) | Без аудита невозможно постфактум объяснить, почему остановился эксперимент | `SRC/experiment/domain/model/GuardrailTrigger.java` (поля: `experimentId`, `guardrailId`, `metricKey`, `threshold`, `actualValue`, `windowSeconds`, `action`, `triggeredAt`). `SRC/experiment/domain/repository/GuardrailTriggerRepository.java`. Таблица `guardrail_triggers` (`003-guardrail-triggers.sql`) | `GET /experiments/{id}/guardrail-triggers` → массив объектов вида `{"metricKey":"error_rate","threshold":0.1,"actualValue":0.35,"windowSeconds":300,"action":"PAUSE","triggeredAt":"2026-02-22T10:15:00Z"}`. Тест: `GuardrailEnforcementServiceTest.shouldSaveGuardrailTriggerRecord()` | Сработавший guardrail (из B5-4) | Done |
| 3.6 | **B5-6** (2 балла) | Пользователь-«подопытный кролик» в 3+ экспериментах одновременно — смещение данных и плохой UX | `SRC/decide/service/DecisionService.java` метод `checkParticipation()`: через `ParticipationPolicyService` получает политику (`maxConcurrentExperiments`, `cooldownSeconds`), через `DecisionRepository.countActiveDecisions()` — текущее кол-во активных участий субъекта. Если превышено — возвращает `DEFAULT` | 1. `PUT /participation-policy` body `{"maxConcurrentExperiments":1,"cooldownSeconds":0}`. 2. Создать и запустить 2 эксперимента на разных флагах. 3. `POST /decide` с `flagKeys:["flag_a","flag_b"]` для одного `subjectId` → один из флагов вернёт `reason: DEFAULT` (участие ограничено). Тест: `DecisionServiceTest.shouldReturnDefaultWhenParticipationLimitReached()` | 2 запущенных эксперимента на разных флагах. Политика `maxConcurrentExperiments=1`. Один `subjectId`. | Done |

---

### B6 — Отчётность и принятие решения (10 баллов)

| ID задания | ID критерия | Проблема/риск | Где реализовано | Как проверяется | Какие данные нужны | Статус |
|---|---|---|---|---|---|---|
| 5.2 | **B6-1** (2 балла) | Без фильтра по периоду отчёт включает исторические данные из других запусков эксперимента | `SRC/report/service/ReportService.java` метод `getReport(UUID experimentId, Instant from, Instant to)` — передаёт окно в `MetricCalculationService`. `MetricCalculationService` фильтрует события по `timestamp BETWEEN from AND to` | `GET /experiments/{id}/report?from=2026-01-01T00:00:00Z&to=2026-01-31T23:59:59Z` — отчёт только за январь. `GET /experiments/{id}/report?from=2026-02-01T00:00:00Z&to=2026-02-28T23:59:59Z` — отчёт только за февраль (разные значения). Тест: `ReportServiceTest.shouldFilterByTimeWindow()` | Эксперимент с событиями в разные периоды | Done |
| 5.3 | **B6-2** (2 балла) | Агрегированный отчёт без разреза вариантов скрывает реальный эффект | `SRC/report/service/ReportService.java` метод `buildVariantReports()` — итерирует по вариантам эксперимента, для каждого считает метрики только по `decisionId` этого варианта | `GET /experiments/{id}/report` → поле `variants` — массив объектов, каждый с `variantKey`, `isControl`, `exposureCount`, `metrics`. Для эксперимента с вариантами `blue`/`red` будет 2 объекта в `variants`. Тест: `ReportServiceTest.shouldSplitMetricsByVariant()` | Эксперимент с 2+ вариантами, события в обоих вариантах | Done |
| 5.4.2 | **B6-3** (2 балла) | Отчёт без метрик эксперимента не даёт ответа на вопрос «сработало или нет» | `SRC/report/service/ReportService.java` итерирует по `experiment.getMetrics()` (список метрик, привязанных при создании), для каждой вызывает `MetricCalculationService.calculate()`. `MetricCalculationService` поддерживает `count`, `ratio`, `average` агрегации | `GET /experiments/{id}/report` → в каждом объекте `variants[i]` поле `metrics` содержит map `{"click_rate": 0.42, "error_rate": 0.02}` — метрики из конфигурации эксперимента. Тест: `ReportServiceTest.shouldIncludeExperimentMetrics()` | Эксперимент с метриками `click_rate` (ratio), `error_rate` (ratio). События exposure + click | Done |
| 2.6 | **B6-4** (2 балла) | Без фиксации исхода эксперимента «просто закрывается» без памяти о решении | `SRC/experiment/service/ExperimentLifecycleService.java` метод `complete()`: принимает `CompleteExperimentRequest` с полями `outcome` (ROLLOUT_WINNER / ROLLBACK / NO_EFFECT), `winnerVariantId` (если ROLLOUT_WINNER), `outcomeComment`. Сохраняет в `Experiment.outcome`, `outcomeComment`, `completedAt` | `POST /experiments/{id}/complete` body: `{"outcome":"ROLLOUT_WINNER","winnerVariantId":"<variant-uuid>","outcomeComment":"Blue button gave +15% CTR"}` → `GET /experiments/{id}` → `status: COMPLETED`, `outcome: ROLLOUT_WINNER`, `outcomeComment: "Blue button..."`. Тест: `ExperimentLifecycleServiceTest.shouldCompleteWithOutcome()` | Эксперимент в `RUNNING` или `PAUSED`. Знать UUID победившего варианта | Done |
| 2.6 | **B6-5** (2 балла) | Решение без обоснования через 3 месяца никто не поймёт — теряется ценность библиотеки знаний | `SRC/experiment/domain/model/Experiment.java` поле `outcomeComment String`. `ExperimentLifecycleService.complete()` валидирует его как обязательный параметр при завершении. Возвращается в `ExperimentResponse.outcomeComment` | `POST /experiments/{id}/complete` body `{"outcome":"NO_EFFECT","outcomeComment":""}` → HTTP 400 (empty comment). С непустым комментарием → `GET /experiments/{id}` содержит `outcomeComment: "Разницы нет, закрываем"`. Тест: `ExperimentLifecycleServiceTest.shouldRequireOutcomeComment()` | Эксперимент в `RUNNING`. Объект CompleteExperimentRequest. | Done |

---

### B7 — Архитектура и ориентируемость (9 баллов)

| ID задания | ID критерия | Проблема/риск | Где реализовано | Как проверяется | Какие данные нужны | Статус |
|---|---|---|---|---|---|---|
| D.4 | **B7-1** (1 балл) | Невнятный нейминг замедляет ревью и создаёт двусмысленность | Все контроллеры используют REST-нейминг: `/flags`, `/experiments`, `/decide`, `/events`, `/event-types`, `/metrics`, `/experiments/{id}/report`, `/notification-channels`, `/notification-rules`, `/experiments/{id}/learning`. Поля: `subjectId`, `decisionId`, `variantKey`, `metricKey`, `flagKey` — говорят сами за себя. Сущности: `FeatureFlag`, `Experiment`, `Variant`, `Guardrail`, `MetricDefinition`, `Decision`, `Event` | Открыть Swagger: `http://localhost/swagger-ui.html` — по названиям эндпоинтов и полей ясно назначение. Альтернативно: `curl http://localhost/v3/api-docs \| jq '[.paths \| keys[]]'` | - | Done |
| D.4 | **B7-2** (1 балл) | Смешанные границы модулей — риск циклических зависимостей и непонятная ответственность | Java-пакеты в `src/main/java/com/halcyon/platform/`: `iam/` (auth), `flag/` (Feature Flags), `experiment/` (lifecycle, review, guardrails), `decide/` (runtime decisions), `event/` (event ingestion, attribution), `metric/` (metric catalog, calculation), `report/` (reporting), `dsl/` (targeting DSL), `notification/` (alerts), `learning/` (learnings library), `common/` (shared infrastructure). Каждый пакет — отдельная ответственность | `ls src/main/java/com/halcyon/platform/` → видны 12 пакетов. `docs/ARCHITECTURE.md` раздел 5 «Карта репозитория» — полное дерево с аннотациями. Circular dependency check: компиляция `./gradlew compileJava` проходит без ошибок | - | Done |
| D.4 | **B7-3** (1 балл) | Матрица без детальных ссылок не помогает быстро найти реализацию | `docs/COMPLIANCE_MATRIX.md` (этот файл) — каждая строка содержит: точный Java-класс/метод или файл SQL, точный curl-запрос для проверки, точные тестовые данные | Открыть этот файл, выбрать любой критерий (например, B4-5), следовать ссылкам на `EventService.java` и `EventServiceTest`, выполнить curl-команды из колонки «Как проверяется» | - | Done |
| D.4 | **B7-4** (1 балл) | Решения, не зафиксированные в документации, «испаряются» после сдачи проекта | `docs/ARCHITECTURE.md` раздел 4 «Архитектурные решения» — 11 решений по шаблону: Проблема → Решение → Обоснование → Риски → Альтернативы. Примеры: MurmurHash3 для бакетинга, JSONB для таргетинг-DSL, @TransactionalEventListener для уведомлений, `confirmExposureByDecisionId()` для out-of-order events | Открыть `docs/ARCHITECTURE.md` раздел 4. Каждое решение трассируется к коду: решение MurmurHash3 → `DecisionService.java:assign()` | - | Done |
| D.4 | **B7-5** (1 балл) | Без C4 Context сложно понять, кто пользуется системой и какие внешние границы | `docs/ARCHITECTURE.md` раздел 1 «C4 L1: Context» — Mermaid-диаграмма с акторами: Admin, Experimenter, Approver, Viewer, Product App (SDK); и инфраструктурой: PostgreSQL 16, Redis 7. Граница: Halcyon A/B Platform | Открыть `docs/ARCHITECTURE.md` раздел 1, просмотреть диаграмму | - | Done |
| D.4 | **B7-6** (1 балл) | Без C4 Container непонятна топология развёртывания | `docs/ARCHITECTURE.md` раздел 2 «C4 L2: Container» — 3 контейнера в Docker-сети: `halcyon-backend` (Spring Boot, порт 80), `halcyon-postgres` (PostgreSQL 16, порт 5432), `halcyon-redis` (Redis 7, порт 6379). Ответственности и ограничения каждого. | Открыть `docs/ARCHITECTURE.md` раздел 2. Сравнить с `docker-compose.yml`. | - | Done |
| D.4 | **B7-7** (1 балл) | Без C4 Component для критичного пути `decide→event→guardrail/report` непонятна внутренняя механика | `docs/ARCHITECTURE.md` раздел 3 «C4 L3: Component» — Mermaid-диаграмма критичных путей: (1) decide-поток: `DecisionController` → `DecisionService` → `TargetingEngine` → `MurmurHash3`; (2) event-поток: `EventController` → `EventService` → `confirmExposureByDecisionId`; (3) guardrail-поток: `@Scheduled GuardrailEnforcementService` → `MetricCalculationService` → `triggerGuardrail`; (4) report-поток: `ReportController` → `ReportService` → `MetricCalculationService`. | Открыть `docs/ARCHITECTURE.md` раздел 3. Пройти путь по диаграмме параллельно с кодом. | - | Done |
| D.4 | **B7-8** (1 балл) | Без карты репозитория новый участник тратит часы на навигацию | `docs/ARCHITECTURE.md` раздел 5 «Карта репозитория» — дерево пакетов с аннотациями всех ключевых классов. Точки входа: `LottyPlatformApplication`, контроллеры, `db.changelog-master.yaml` | Открыть `docs/ARCHITECTURE.md` раздел 5. Найти нужный компонент за < 30 секунд. | - | Done |
| D.4 | **B7-9** (1 балл) | Скрытые ограничения всплывают во время демо и снижают доверие | `docs/ARCHITECTURE.md` раздел 6 «Ключевые ограничения» — 12 строк: channel senders (реальные HTTP-вызовы, credentials-dependent), no ML similarity, нет SRM-detector, Redis-кэш TTL, нет горизонтального масштабирования и т.д. | Открыть `docs/ARCHITECTURE.md` раздел 6. Сравнить с ограничениями из RUNBOOK.md. | - | Done |

---

### B8 — Тестирование (3 балла)

| ID задания | ID критерия | Проблема/риск | Где реализовано | Как проверяется | Какие данные нужны | Статус |
|---|---|---|---|---|---|---|
| D.4 | **B8-1** (1 балл) | Только позитивные тесты не покрывают граничные случаи и ошибки интеграции | Негативные тесты во всех модулях. Примеры: `EventServiceTest.shouldRejectEventWithUnknownEventType()`, `ExperimentLifecycleServiceTest.shouldNotAllowStartFromDraft()`, `ExperimentValidationServiceTest.shouldFailWhenWeightsSumIsNotHundred()`, `AuthServiceTest.shouldFailLoginWithWrongPassword()`, `NotificationDispatchServiceTest.shouldDeduplicateNotification()`, `DecisionServiceTest.shouldReturnDefaultForNonMatchingAttributes()`. Всего: 100+ негативных тестов | `./gradlew test --tests "*.shouldReject*" --tests "*.shouldFail*" --tests "*.shouldNotAllow*" --tests "*.shouldThrow*"` → все проходят. Или: `./gradlew test` → в отчёте `build/reports/tests/test/index.html` искать `negative`/`reject`/`fail` | - | Done |
| D.4 | **B8-2** (1 балл) | Юнит-тесты не гарантируют корректную интеграцию между модулями в реальном контексте | E2E-тесты на Testcontainers: `ExperimentLifecycleE2eTest` (56 тестов, полный lifecycle через HTTP), `ApproverGroupE2eTest` (23 тестов, ревью через HTTP). `BaseIntegrationTest` поднимает Spring Boot + PostgreSQL in Docker. `TestRestTemplate` с `JdkClientHttpRequestFactory` делает реальные HTTP-запросы | `./gradlew test --tests "*.e2e.*"` → 161 E2E тестов проходят. Или: `./gradlew test` → BUILD SUCCESSFUL, 944 тестов | Docker должен быть запущен (Testcontainers) | Done |
| D.4 | **B8-4** (1 балл) | Без измеримого покрытия нельзя оценить полноту тестирования | JaCoCo 0.8.12 настроен в `build.gradle.kts`. Генерирует HTML+XML отчёт. Результат: **93% instructions / 84% branches**. Детализация по модулям в `docs/TESTING.md` раздел 4. | `./gradlew build` → `open build/reports/jacoco/html/index.html`. Или в CI: `./gradlew jacocoTestReport`. Команды в `docs/TESTING.md` раздел 2. | - | Done |

---

### B9 — Эксплуатационная готовность и наблюдаемость (6 баллов)

| ID задания | ID критерия | Проблема/риск | Где реализовано | Как проверяется | Какие данные нужны | Статус |
|---|---|---|---|---|---|---|
| 3.7 | **B9-1** (1 балл) | Без readiness жюри не знает, когда система готова принимать запросы | `SRC/common/infrastructure/web/ProbeController.java` `GET /ready` → Spring Boot Actuator `ReadinessStateHealthIndicator` + кастомная проверка DB + Redis. `application.yml`: `management.endpoint.health.group.readiness.include: "db, redis, readinessState"`. Healthcheck в `docker-compose.yml`: `test: ["CMD-SHELL", "curl -f http://localhost/ready || exit 1"]` | `curl http://localhost/ready` → HTTP 200, body: `{"status":"UP","components":{"db":{"status":"UP"},"redis":{"status":"UP"}}}`. Время ожидания: ≤90 секунд при `docker compose up`. | Docker Compose | Done |
| 3.7 | **B9-2** (1 балл) | Без liveness нельзя понять, живёт ли процесс или завис | `SRC/common/infrastructure/web/ProbeController.java` `GET /health` → Spring Boot Actuator LivenessStateHealthIndicator. Возвращает 200 всегда, когда процесс запущен (независимо от состояния БД) | `curl http://localhost/health` → HTTP 200, body: `{"status":"UP","..."}`. В `docker-compose.yml` healthcheck backend использует `/health`. | Docker Compose | Done |
| D.4 | **B9-3** (1 балл) | Без метрик нельзя оценить нагрузку, ошибки и бизнес-показатели в production | Micrometer + Prometheus: `application.yml` `management.endpoints.web.exposure.include: "health, prometheus, info, metrics"`. Кастомные метрики: `halcyon_decisions_total` (Counter в `DecisionService`), `halcyon_events_ingested_total` (Counter в `EventService`), `halcyon_guardrail_triggers_total` (Counter в `GuardrailEnforcementService`), `halcyon_decide_latency_seconds` (Timer). Spring Boot auto-metrics: HTTP запросы, JVM, thread pools | `curl http://localhost/actuator/prometheus \| grep halcyon` → выводит `halcyon_decisions_total{...}`, `halcyon_events_ingested_total{...}`, `halcyon_guardrail_triggers_total{...}`. `curl http://localhost/actuator/prometheus \| grep http_server_requests` → стандартные HTTP-метрики. | Docker Compose, несколько тестовых запросов к `/decide` и `/events` | Done |
| D.4 | **B9-4** (1 балл) | Неструктурированные логи невозможно парсить и алертить по ним | `logback-spring.xml` + Logstash Logback Encoder: каждый лог-строка — JSON с полями `timestamp`, `level`, `logger`, `message`, `traceId` (если активен). `@Slf4j` в сервисах: `log.info("Decision made: flagKey={}, reason={}", flagKey, reason)` | `docker compose logs backend 2>&1 \| head -5 \| python3 -m json.tool` → каждая строка парсится как JSON. Или: `docker compose logs backend \| grep '"level"'` → структурированные поля. Пример в `docs/OBSERVABILITY.md` раздел 3. | Docker Compose (running) | Done |
| D.4 | **B9-6** (1 балл) | Без механизма очистки данных БД будет расти бесконечно и деградировать | `SRC/event/service/DataRetentionService.java` — `@Scheduled(cron="0 0 3 * * *")` удаляет события и решения старше `retention.events.days` (default: 90 дней). Индексы в миграциях: `events.timestamp`, `decisions.created_at` — для быстрого удаления. Redis TTL на ключи кэша. | Описание в `docs/OBSERVABILITY.md` раздел 5. Класс: `SRC/event/service/DataRetentionService.java`. Конфиг в `application.yml`: `retention.events.days: 90`. | - | Done |
| D.4 | **B9-7** (1 балл) | Горячие пути без индексов деградируют под нагрузкой | Liquibase-миграции создают индексы: `decisions.flag_key` + `decisions.experiment_id` + `decisions.created_at` (Liquibase `005-decision-indexes.sql`). `events.event_id` (unique, дедуп), `events.decision_id`, `events.timestamp`. Redis-кэш для `DecisionConfigCache` (TTL 60s) — снижает нагрузку на БД при `/decide`. `@Query` с `nativeQuery=true` используется там, где JPQL неэффективен (similarity queries). | `docker exec halcyon-postgres psql -U lotty_user -d lotty_db -c "\d+ decisions"` → видны индексы. `curl http://localhost/actuator/prometheus \| grep halcyon_decide_latency` → p99 < 50ms при нагрузке. Описание в `docs/OBSERVABILITY.md` раздел 6. | Docker Compose | Done |

---

### B10 — Инженерная дисциплина (2 балла)

| ID задания | ID критерия | Проблема/риск | Где реализовано | Как проверяется | Какие данные нужны | Статус |
|---|---|---|---|---|---|---|
| D.4 | **B10-1** (1 балл) | Без линтинга код расходится по стилю и деградирует | Spotless plugin в `build.gradle.kts` с Eclipse Java Formatter (`config/codestyle.xml`, Eclipse 4.21). Применяется к `src/main/java/**/*.java` и `src/test/java/**/*.java`. CI-check: `./gradlew spotlessCheck`. | `./gradlew spotlessCheck` → `BUILD SUCCESSFUL` (0 нарушений). При нарушении: `./gradlew spotlessApply` автоматически форматирует. | - | Done |
| D.4 | **B10-2** (1 балл) | Без форматирования PR-диффы засорены пробелами, а ревью затруднено | Spotless `./gradlew spotlessApply` автоматически применяет Eclipse Java Formatter. `config/codestyle.xml` — точный стиль (отступ 4 пробела, фигурные скобки, импорты). В Gradle Task `build` включает `spotlessCheck` через `dependsOn`. | `./gradlew spotlessApply && ./gradlew build` → BUILD SUCCESSFUL. Изменить форматирование в любом Java-файле (лишний пробел) → `./gradlew spotlessCheck` → FAILED. `./gradlew spotlessApply` → исправляет автоматически. | - | Done |

---

## Дополнительные фичи (FX)

### Допфича 1: Notification Platform (Секция C7) — до 7 баллов

#### Целевой сценарий для демо

```bash
# 1. Получить токен
TOKEN=$(curl -s -X POST http://localhost/auth/login \
  -H 'Content-Type: application/json' \
  -d '{"email":"admin@lotty.iternal","password":"lotty_hard_pass_1"}' | jq -r .accessToken)

# 2. Создать канал доставки (TELEGRAM)
CHANNEL_ID=$(curl -s -X POST http://localhost/notification-channels \
  -H "Authorization: Bearer $TOKEN" \
  -H 'Content-Type: application/json' \
  -d '{"name":"Team Telegram","channelType":"TELEGRAM","config":{"botToken":"<REAL_BOT_TOKEN>","chatId":"<REAL_CHAT_ID>"},"isActive":true}' \
  | jq -r .id)

# 3. Создать правило: уведомлять при EXPERIMENT_STARTED для всех экспериментов
RULE_ID=$(curl -s -X POST http://localhost/notification-rules \
  -H "Authorization: Bearer $TOKEN" \
  -H 'Content-Type: application/json' \
  -d "{\"name\":\"Notify on start\",\"sourceType\":\"ALL\",\"eventType\":\"EXPERIMENT_STARTED\",\"severity\":\"INFO\",\"channelId\":\"$CHANNEL_ID\",\"rateLimitCount\":5,\"rateLimitWindowSeconds\":60,\"dedupWindowSeconds\":300,\"isActive\":true}" \
  | jq -r .id)

# 4. Создать и запустить эксперимент (lifecycle triggers notification)
# ... (создать эксперимент, submit-review, approve, start)

# 5. Проверить историю уведомлений
curl -s "http://localhost/notifications/history" \
  -H "Authorization: Bearer $TOKEN" | jq .
# → запись со status: "SENT", eventType: "EXPERIMENT_STARTED"
# Важно: при недействительных credentials запись получит status: "FAILED";
# для status: "SENT" необходимы реальные botToken + chatId (Telegram) или webhookUrl (Slack)
```

| ID задания | ID критерия | Проблема/риск | Где реализовано | Как проверяется | Какие данные нужны | Статус |
|---|---|---|---|---|---|---|
| 7.2-7.5 | **FX-1** (4 балла) | Команды не узнают о lifecycle-событиях и guardrail-срабатываниях без мониторинга дашборда | **Ядро:** `SRC/notification/` — 40+ Java-классов. **Event flow:** `ExperimentLifecycleService` → `NotificationEventPublisher.publishLifecycleEvent()` → `ApplicationEventPublisher` → `@TransactionalEventListener(AFTER_COMMIT) NotificationEventListener` → `NotificationDispatchService`. **Каналы:** `TelegramChannelSender` (Telegram Bot API), `SlackChannelSender` (Slack Incoming Webhook), `EmailChannelSender` (SMTP) — реальные HTTP-запросы. **Шумоподавление:** дедупликация по SHA-256 fingerprint от `(eventType + experimentId)` в окне `dedupWindowSeconds`; rate limiting по счётчику `countSentByRuleIdSince()` в окне `rateLimitWindowSeconds` | **Шаг 1:** Создать channel + rule (curl выше). **Шаг 2:** Запустить эксперимент → `NotificationEventListener` срабатывает AFTER_COMMIT. **Шаг 3:** `GET /notifications/history` → запись `{status:"SENT", eventType:"EXPERIMENT_STARTED", channelId:"..."}`. **Шаг 4 (dedup):** Запустить второй эксперимент в течение `dedupWindowSeconds` → новая запись `{status:"DEDUPLICATED"}`. **Шаг 5 (rate limit):** Отправить 6+ событий в 60 секунд при `rateLimitCount=5` → `{status:"RATE_LIMITED"}`. **Тесты:** `NotificationDispatchServiceTest` (7+ тестов), `NotificationChannelServiceTest`, `NotificationRuleServiceTest` | Channel TELEGRAM + Rule с `sourceType=ALL, eventType=EXPERIMENT_STARTED`. Несколько экспериментов для демо дедупликации и rate limiting | Done |
| 7.2-7.5 | **FX-2** (3 балла) | Если ограничения не задокументированы, жюри примет stub за production | **Документация в `docs/ARCHITECTURE.md` раздел 6 (ограничения):** (1) Channel senders делают реальные HTTP-запросы: `TelegramChannelSender` — Telegram Bot API, `SlackChannelSender` — Slack Webhook, `EmailChannelSender` — SMTP; при недействительных credentials запись получает `status=FAILED`; (2) Нет retry при ошибке доставки — `@TransactionalEventListener` single attempt; (3) fingerprint дедупликации — eventType+experimentId (не включает вариант или метрику); (4) Rate limit — глобальный per rule, не per recipient; (5) Уведомления только для EXPERIMENT_* и GUARDRAIL_TRIGGERED событий (не для DATA_QUALITY_ALERT из-за отсутствия DQ-детектора); (6) `@TransactionalEventListener(AFTER_COMMIT)` гарантирует что уведомление отправляется только после успешного коммита транзакции, но при рестарте приложения событие не будет переотправлено | Открыть `docs/ARCHITECTURE.md` раздел 6, строки по notification. Проверить `TelegramChannelSender.send()` → вызов RestClient к Telegram Bot API. Проверить `SlackChannelSender.send()` → вызов RestClient к Slack Webhook. Проверить `NotificationDispatchServiceTest.shouldNotSendWhenRateLimitExceeded()` | - | Done |

---

### Допфича 2: Learnings Library (Секция C9) — до 7 баллов

#### Целевой сценарий для демо

```bash
# 1. Получить токен (admin)
TOKEN=...

# 2. Создать experiment A, запустить, завершить
EXP_A_ID=... # (create + submit + approve + start + complete)

# 3. Создать learning для experiment A
curl -s -X POST "http://localhost/experiments/$EXP_A_ID/learning" \
  -H "Authorization: Bearer $TOKEN" \
  -H 'Content-Type: application/json' \
  -d '{
    "hypothesis": "Синяя кнопка повышает CTR на главном экране",
    "mainMetricKey": "click_rate",
    "guardrailsSummary": {"thresholds": {"error_rate": 0.05}},
    "result": "WIN",
    "outcomeSummary": "Синяя кнопка дала +18% CTR, ошибки в норме",
    "tags": ["checkout", "ui-button", "cta"],
    "links": ["https://wiki.example.com/exp-A"],
    "notes": "Лучше работает на iOS, на Android разницы нет",
    "isComplete": true
  }'

# 4. Поиск learnings по ключевому слову
curl -s "http://localhost/learnings?q=кнопка" \
  -H "Authorization: Bearer $TOKEN" | jq .

# 5. Поиск похожих для нового эксперимента B на том же флаге btn_color
curl -s "http://localhost/experiments/$EXP_B_ID/similar-learnings" \
  -H "Authorization: Bearer $TOKEN" | jq .
# → эксперимент A с similarityReason: "same flag key and same metric and same functional zone"

# 6. История изменений learning
curl -s "http://localhost/experiments/$EXP_A_ID/learning/changelog" \
  -H "Authorization: Bearer $TOKEN" | jq .
```

| ID задания | ID критерия | Проблема/риск | Где реализовано | Как проверяется | Какие данные нужны | Статус |
|---|---|---|---|---|---|---|
| 9.1-9.6 | **FX-1** (4 балла) | Без библиотеки знаний команды повторяют одни и те же эксперименты снова и снова | **CRUD:** `SRC/learning/service/LearningService.java` (create, update, getByExperimentId, search). **Поиск:** `ExperimentLearningRepository.search(query, result, mainMetricKey, ownerId, from, to, flagKey)` — JPQL с `LOWER(l.hypothesis) LIKE %query%` или `tags LIKE %query%`. **5 сигналов similarity:** (1) `flagKey` — тот же флаг; (2) `metric` — тот же `mainMetricKey`; (3) `tags` — пересечение JSONB тегов (нативный SQL с `jsonb_array_elements_text`); (4) `guardrailMetric` — тот же ключ метрики в guardrail (JPQL через `Guardrail` entity); (5) `variantCount` — одинаковое количество вариантов. **Аудит:** `LearningChangeLogRepository`, `LearningChangeLog` entity — каждое изменение с `changedBy`, `changedAt`, `oldSnapshot`/`newSnapshot` (JSONB). **Политика:** `ExperimentLifecycleService.complete()` с `@Value("${learning.enforce-on-complete:true}")` — блокирует завершение без learning с `isComplete=true` (через `existsByExperimentIdAndIsCompleteTrue()`). Ошибка: 409 LRN_003. Отключается через `LEARNING_ENFORCE_ON_COMPLETE=false` | Сценарий демо выше (curl-команды). Тесты: `LearningServiceTest` — вложенные классы `FindSimilar.returnsSimilarByFlagKey()`, `returnsSimilarByTags()`, `returnsSimilarByGuardrailMetric()`, `includesTagsAndLinksInResponse()`. `./gradlew test --tests "*.LearningServiceTest"` → все проходят | 2 завершённых эксперимента на одном флаге `btn_color` с одинаковыми тегами `["checkout"]` и метрикой `click_rate`. Learning для первого. `GET /experiments/{id}/similar-learnings` для второго. | Done |
| 9.1-9.6 | **FX-2** (3 балла) | Нереалистичные ожидания от similarity приводят к разочарованию при демо | **Документация в `docs/ARCHITECTURE.md` раздел 6 (ограничения):** (1) Similarity — rule-based (5 сигналов), не ML/embedding-based; нет нейронных моделей похожести текстов; (2) Полнотекстовый поиск — `LIKE '%query%'` в JPQL, не полноценный FTS (pg_trgm/tsvector); (3) Теги — пересечение JSONB-массивов через нативный SQL `jsonb_array_elements_text`, работает только если теги хранятся как JSON-массив строк; (4) Политика enforce-on-complete **включена** по умолчанию (`LEARNING_ENFORCE_ON_COMPLETE=true`); требует `isComplete=true`, не просто существование записи; (5) Аудит-лог хранит snapshot как JSONB-строку, десериализация через ObjectMapper при чтении; (6) `SimilarLearningResponse` не ранжирует по весу сигналов — просто объединяет 5 списков с деду по `id`. | Открыть `docs/ARCHITECTURE.md` раздел 6. Проверить `ExperimentLearningRepository.findSimilarByTags()` — нативный SQL, не JPA DSL. Тест `LearningServiceTest.FindSimilar` — mock репозитория, нет реальных embedding-запросов | - | Done |

---

### Допфича 3: Experiment Insights (Секция C8) — до 7 баллов

#### Целевой сценарий для демо

```bash
# 1. Получить токен
TOKEN=$(curl -s -X POST http://localhost/auth/login \
  -H 'Content-Type: application/json' \
  -d '{"email":"admin@lotty.iternal","password":"lotty_hard_pass_1"}' | jq -r .accessToken)

# 2. Data quality dashboard для эксперимента
curl -s "http://localhost/experiments/$EXP_ID/insights/data-quality" \
  -H "Authorization: Bearer $TOKEN" | jq .
# → { totalEvents, acceptedEvents, rejectedEvents, duplicateEvents,
#     rejectionRate, duplicateRate, attributionCompleteness,
#     avgDeliveryLatencyMs, p95DeliveryLatencyMs,
#     topRejectionReasons: [...], trafficSkew: [...] }

# 3. Доступные ключи сегментации (обнаруженные JSONB-ключи из properties)
curl -s "http://localhost/experiments/$EXP_ID/insights/segments/keys" \
  -H "Authorization: Bearer $TOKEN" | jq .
# → ["country", "platform", "version"]

# 4. Сегментированный отчёт по стране
curl -s "http://localhost/experiments/$EXP_ID/insights/segments?key=country&from=2026-01-01T00:00:00Z&to=2026-12-31T23:59:59Z" \
  -H "Authorization: Bearer $TOKEN" | jq .
# → { experimentId, segmentKey: "country", segments: [
#       { segmentValue: "US", variants: [{ variantKey: "blue", metrics: {click_rate: 0.12} }, ...] },
#       { segmentValue: "DE", variants: [...] }
#     ] }

# 5. CSV-экспорт отчёта
curl -s "http://localhost/experiments/$EXP_ID/report/export?from=2026-01-01T00:00:00Z&to=2026-12-31T23:59:59Z" \
  -H "Authorization: Bearer $TOKEN" -o report.csv
cat report.csv
# → variant_key,is_control,metric_key,value
#    blue,true,click_rate,0.234000
#    red,false,click_rate,0.312000

# 6. Shareable report link (ТЗ 8.4) — постоянная ссылка без авторизации
SHARE_TOKEN=$(curl -s -X POST "http://localhost/experiments/$EXP_ID/report/share" \
  -H "Authorization: Bearer $TOKEN" \
  -H 'Content-Type: application/json' \
  -d '{"from":"2026-01-01T00:00:00Z","to":"2026-12-31T23:59:59Z"}' \
  | jq -r .token)
# → {"token":"<uuid>","shareUrl":"/report/shared/<uuid>","experimentId":"...","createdAt":"..."}

# Доступ без Authorization — публичная ссылка
curl -s "http://localhost/report/shared/$SHARE_TOKEN" | jq .
# → полный ExperimentReportResponse без авторизационного заголовка
```

| ID задания | ID критерия | Проблема/риск | Где реализовано | Как проверяется | Какие данные нужны | Статус |
|---|---|---|---|---|---|---|
| 8.2 | **FX-3a** (2 балла) | Без видимости качества данных непонятно, можно ли доверять результатам | **Data Quality:** `SRC/insight/service/DataQualityService.java` — запрашивает `event_audit_log` (таблица `009-insight-schema.sql`) для rejection/duplicate rate + top reasons, `events` для attribution completeness (доля `exposureConfirmed=true`) и delivery latency (avg + p95 через `AVG/PERCENTILE_CONT` на `received_at - event_timestamp`), `decisions` для traffic skew (actual vs expected по `Variant.weight`). Аудит-лог пишется в `EventService.saveAuditLog()` при каждом инжесте. **DTO:** `SRC/insight/dto/response/DataQualityResponse.java` — вложенные `ReasonCount`, `VariantSkew` | `GET /experiments/{id}/insights/data-quality` → JSON с `totalEvents`, `rejectionRate`, `duplicateRate`, `attributionCompleteness`, `avgDeliveryLatencyMs`, `p95DeliveryLatencyMs`, `topRejectionReasons[{reason,count}]`, `trafficSkew[{variantKey,expectedPercent,actualPercent,skewPercent}]`. Тесты: `DataQualityServiceTest` (5 тестов: rates, empty, attribution, skew, top reasons) | Запущенный эксперимент с событиями (accepted/rejected/duplicate). `POST /events` с различными outcome. | Done |
| 8.3 | **FX-3b** (2 балла) | Агрегированные метрики не показывают, как эксперимент работает для разных аудиторий | **Segmentation:** `SRC/insight/service/SegmentationService.java` — нативный SQL `EventRepository.countBySegment()` группирует события по `properties ->> :key`, `variant_id`, `event_type`. Поддерживает любые JSONB-ключи из event properties (country, platform, version, screen и т.д.). Для каждого сегмента вычисляет метрики (count/ratio) из grouped counts. `EventRepository.findDistinctPropertyKeys()` обнаруживает доступные ключи через `jsonb_object_keys()`. **DTO:** `SRC/insight/dto/response/SegmentedReportResponse.java` — Segment → VariantMetrics → metrics map | `GET /experiments/{id}/insights/segments?key=country` → JSON с разбивкой метрик по сегменту × варианту. `GET /experiments/{id}/insights/segments/keys` → список обнаруженных ключей. Тесты: `SegmentationServiceTest` (3 теста: segment by country, missing key, available keys) | События с `properties: {"country":"US","platform":"ios"}` | Done |
| 8.4 | **FX-3c** (2 балла) | Без экспорта данные остаются внутри системы и недоступны для внешних инструментов | **CSV Export:** `SRC/insight/service/ExportService.java` — переиспользует `ReportService.getReport()`, форматирует как CSV: `variant_key,is_control,metric_key,value`. Поддерживает CSV escaping (запятые, кавычки, переносы строк). **Controller:** `GET /experiments/{id}/report/export?from=&to=` → `Content-Type: text/csv`, `Content-Disposition: attachment`. \*\*Shareable links (8.4):\*\* `POST /experiments/{id}/report/share` создаёт постоянную ссылку с UUID-токеном. `GET /report/shared/{token}` — публичный эндпоинт без авторизации, делегирует в `ReportService.getReport(from, to)` — см. FX-3e | `GET /experiments/{id}/report/export` → CSV-файл с корректными заголовками и данными. Тесты: `ExportServiceTest` (2 теста: format, empty) | Запущенный эксперимент с событиями | Done |
| 8.2-8.4 | **FX-3d** (1 балл) | Без API-контроллера сервисы недоступны через HTTP | **Controller:** `SRC/insight/controller/InsightController.java` — 5 эндпоинтов, все `@PreAuthorize("hasAnyRole('ADMIN','EXPERIMENTER','APPROVER','VIEWER')")`: (1) `GET /{id}/insights/data-quality`, (2) `GET /{id}/insights/segments/keys`, (3) `GET /{id}/insights/segments?key=&from=&to=`, (4) `GET /{id}/report/export?from=&to=`, (5) `POST /{id}/report/share` (создать токен). `SRC/insight/controller/SharedReportController.java` — публичный `GET /report/shared/{token}` (без авторизации, `SecurityConfig.permitAll()`). Error codes: `INVALID_SEGMENT_KEY (INS_001)`, `SHARE_LINK_NOT_FOUND (INS_002)`. Тесты: `InsightControllerTest` (4+ теста), `SharedReportControllerTest` (2 теста) | Swagger UI → разделы "Insights" и "Shared Reports". `curl -X POST /experiments/{id}/report/share` → `{"token":"<uuid>","shareUrl":"/report/shared/<uuid>"}`. `curl /report/shared/<uuid>` без `Authorization` → 200 с отчётом. | - | Done |
| 8.4 | **FX-3e** (2 балла) | Без постоянных ссылок отчёт доступен только авторизованным пользователям — невозможно поделиться с внешней аудиторией | **ShareableLinkService:** `SRC/insight/service/ShareableLinkService.java` — `createLink(experimentId, from, to, createdById)`: проверяет существование эксперимента через `ExperimentService.findById()`, генерирует `UUID token = UUID.randomUUID()`, сохраняет `ReportShareLink` (таблица `report_share_links`, changeset `010`). `resolveReport(token)`: находит ссылку по токену, делегирует в `ReportService.getReport(experimentId, fromTs, toTs)`. Неизвестный токен → `404 INS_002`. **SecurityConfig:** `GET /report/shared/**` → `permitAll()`. Ссылка постоянная (no TTL). | `POST /experiments/{id}/report/share -H "Authorization: Bearer $TOKEN"` → `{"token":"<uuid>","shareUrl":"/report/shared/<uuid>","from":null,"to":null,"createdAt":"..."}`. `curl http://localhost/report/shared/<uuid>` **без токена** → 200 с `ExperimentReportResponse`. `curl /report/shared/00000000-0000-0000-0000-000000000000` → 404 `INS_002`. Тесты: `ShareableLinkServiceTest` (5 тестов: createLink, experimentNotFound, fromTo, resolveReport, unknownToken), `SharedReportControllerTest` (2 теста). | Запущенный или завершённый эксперимент. Авторизованный токен для создания ссылки. Затем запрос без токена. | Done |

---

### Допфича 4: Domain Conflict Resolution (Секция C11) — до 7 баллов

#### Целевой сценарий для демо

```bash
# 1. Создать эксперимент HI (priority=10, bid=5.0, domain="checkout")
# 2. Создать эксперимент LO (priority=5, bid=2.0, domain="checkout")
# 3. Создать эксперимент BID (priority=10, bid=8.0, domain="checkout")

# 4. Запросить решение для пользователя
curl -s -X POST http://localhost/decide \
  -H 'Content-Type: application/json' \
  -d '{"subjectId":"user-1","flagKeys":["flag_hi","flag_lo","flag_bid"],"attributes":{}}'
# -> Победит BID (т.к. приоритет 10 как у HI, но bid выше: 8.0 > 5.0).
# -> HI и LO получат reason: "DEFAULT" (проигрыш в конфликте).
```

| ID задания | ID критерия | Проблема/риск | Где реализовано | Как проверяется | Какие данные нужны | Статус |
|---|---|---|---|---|---|---|
| 11.1-11.5 | **FX-4a** (4 балла) | Пересекающиеся эксперименты в одной зоне (например, checkout) смешивают эффекты, делая аналитику неинтерпретируемой | **Ядро:** `SRC/decide/service/DecisionService.java` методы `resolveConflicts()` и `buildFlagDecision()`. **Модель:** `Experiment.conflictDomains` (JSONB массив строк). **Алгоритм:** 1. Собираются все активные эксперименты для запрошенных флагов. 2. Группируются по доменам. 3. В каждом домене выбирается ровно один победитель (Mutual Exclusion). 4. Проигравшие эксперименты принудительно возвращают DEFAULT. | **Шаг 1:** Создать 2 эксперимента с общим `conflictDomain: ["ui_checkout"]`. **Шаг 2:** Установить разный приоритет (10 vs 5). **Шаг 3:** `POST /decide` -> флаг с низким приоритетом вернул DEFAULT. **Шаг 4 (Bid):** Создать 2 эксперимента с равным приоритетом, но разным `bid` (5.0 vs 8.0). **Шаг 5:** `POST /decide` -> победил эксперимент с более высокой ставкой. **Тесты:** `DecisionServiceTest.shouldResolveConflictsByPriority()`, `DecisionE2eTest` | 3 эксперимента на разных флагах, но с общим доменом. Разные комбинации priority и bid. | Done |
| 11.1-11.5 | **FX-4b** (3 балла) | Сложные правила выбора победителя без документации выглядят как баг | **Документация в `docs/ARCHITECTURE.md` раздел 4.11 и 6:** (1) Поддерживается Mutual Exclusion: только один эксперимент в домене для конкретного субъекта; (2) Приоритезация: сначала по полю `priority` (чем выше число, тем выше приоритет); (3) Tie-breaking: при равном приоритете используется `bid` (ставка); (4) Если и приоритет, и ставка равны — используется детерминированный выбор по UUID эксперимента; (5) Один эксперимент может входить в несколько доменов одновременно — он должен победить во ВСЕХ своих доменах, чтобы показаться пользователю (принцип консервативности) | Открыть `docs/ARCHITECTURE.md`, найти раздел по конфликтам. Проверить `DecisionService.java` — логика `isWinnerInAllDomains`. | - | Done |
