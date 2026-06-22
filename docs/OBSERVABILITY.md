# Наблюдаемость и эксплуатационная готовность: Halcyon A/B Platform

## 1. Health & Readiness Probes

### Семантика liveness vs readiness

| Проба | Эндпоинт | Семантика | Когда DOWN |
|---|---|---|---|
| **Liveness** | `GET /health` | Процесс жив и функционирует в базовом режиме | Никогда в нормальных условиях (только при JVM crash или deadlock) |
| **Readiness** | `GET /ready` | Приложение готово принимать входящий трафик | Пока PostgreSQL или Redis не готовы к соединениям |

В Kubernetes `livenessProbe` управляет рестартом пода, `readinessProbe` — включением в балансировщик. Платформа экспонирует оба эндпоинта стандартным способом через Spring Boot Actuator.

### Эндпоинты

```bash
# Liveness
curl -s http://localhost/health | jq .

# Readiness
curl -s http://localhost/ready | jq .
```

### Ожидаемый JSON-ответ: /health (liveness)

```bash
curl -s http://localhost/health | jq .
```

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
    "diskSpace": {
      "status": "UP",
      "details": {
        "total": 494384795648,
        "free": 412000000000,
        "threshold": 10485760,
        "path": "/.",
        "exists": true
      }
    },
    "livenessState": {
      "status": "UP"
    },
    "ping": {
      "status": "UP"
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

### Ожидаемый JSON-ответ: /ready (readiness)

```bash
curl -s http://localhost/ready | jq .
```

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

Эндпоинт `/ready` включает только компоненты из группы `readiness`: PostgreSQL (`db`), Redis (`redis`) и `readinessState` (внутреннее состояние Spring). При `"status": "DOWN"` на любом из них приложение считается не готовым к трафику.

### Конфигурация в application.yml

```yaml
management:
  server:
    port: 80
  endpoints:
    web:
      exposure:
        include: "health, prometheus, info, metrics"
      base-path: /actuator
  endpoint:
    health:
      probes:
        enabled: true          # Включает /actuator/health/liveness и /actuator/health/readiness
      show-details: always     # Показывает детали компонентов без авторизации
      group:
        readiness:
          include: "db, redis, readinessState"   # Только эти компоненты в /ready
```

Актуатор работает на том же порту `80`, что и само приложение. Экспонированы: `/actuator/health`, `/actuator/prometheus`, `/actuator/info`, `/actuator/metrics`.

Кастомные пути для проб настроены в `ProbeController` (`/health` и `/ready`), которые внутри вызывают соответствующие actuator-группы.

---

## 2. Структурированные логи

### Конфигурация (logback-spring.xml)

Файл: `src/main/resources/logback-spring.xml`

| Профиль | Формат | Библиотека |
|---|---|---|
| Production (`!test`) | JSON через `LogstashEncoder` | `net.logstash.logback:logstash-logback-encoder:8.0` |
| Test (`test`) | Plain text | Стандартный `PatternLayout` |

Производственный профиль выводит структурированный JSON в stdout контейнера. Это позволяет агрегировать логи через любой JSON-совместимый стек (ELK, Loki, CloudWatch, etc.) без дополнительного парсинга.

В production:
- Уровень для платформенного кода (`com.halcyon.platform`): `DEBUG`
- Уровень для Spring Framework: `WARN`
- Уровень для Hibernate: `WARN`
- Уровень для Liquibase: `INFO`

### Пример JSON-строки лога (production)

```json
{
  "@timestamp": "2026-02-22T10:34:56.789Z",
  "level": "INFO",
  "logger_name": "c.h.p.e.s.ExperimentLifecycleService",
  "thread_name": "virtual-thread-42",
  "message": "Experiment completed: id=82907dba-1234-5678-abcd-ef1234567890, outcome=ROLLOUT_WINNER",
  "caller_class_name": "com.halcyon.platform.experiment.service.ExperimentLifecycleService",
  "caller_method_name": "complete",
  "caller_line_number": "147"
}
```

При наличии traceId (например, при интеграции с Spring Cloud Sleuth или Micrometer Tracing):

```json
{
  "@timestamp": "2026-02-22T10:34:57.001Z",
  "level": "DEBUG",
  "logger_name": "c.h.p.decide.service.DecisionService",
  "thread_name": "virtual-thread-15",
  "message": "Decision: subjectId=user-42, flagKey=btn_color, reason=EXPERIMENT, variant=blue",
  "traceId": "4bf92f3577b34da6a3ce929d0e0e4736",
  "spanId": "00f067aa0ba902b7"
}
```

### Просмотр логов

```bash
# Следить за логами backend в реальном времени
docker compose logs -f backend

# Последние 100 строк логов
docker compose logs --tail=100 backend

# Фильтрация по уровню ERROR
docker compose logs backend 2>&1 | grep '"level":"ERROR"'

# Форматирование JSON-логов с jq
docker compose logs backend 2>&1 | grep '^{' | jq '{time: .["@timestamp"], level, msg: .message}'
```

---

## 3. Prometheus-метрики

### Эндпоинт

```bash
# Все метрики
curl -s http://localhost/actuator/prometheus

# Только платформенные метрики
curl -s http://localhost/actuator/prometheus | grep "^halcyon"

# Конкретная метрика с grep
curl -s http://localhost/actuator/prometheus | grep "halcyon_decisions_total"
```

### 3.1 Кастомные платформенные метрики

| Метрика | Тип | Labels | Описание | На что обращать внимание |
|---|---|---|---|---|
| `halcyon_decisions_total` | Counter | `reason=EXPERIMENT\|DEFAULT` | Количество вызовов `/decide`. Label `reason` позволяет разделить трафик: сколько пользователей попало в эксперименты, сколько получили default. | Резкий рост `reason=DEFAULT` при ожидаемо работающем эксперименте может сигнализировать о проблеме с таргетингом или статусом эксперимента. |
| `halcyon_events_ingested_total` | Counter | `status=accepted\|rejected\|duplicate` | Количество событий по результату обработки. | Высокий `status=rejected` может означать неправильный `eventTypeKey` в клиентском коде. Рост `status=duplicate` — проблема идемпотентности на стороне клиента. |
| `halcyon_guardrails_triggered_total` | Counter | `action=PAUSE\|ROLLBACK` | Количество срабатываний guardrail-проверок. Каждый counter-инкремент означает, что guardrail-условие сработало и эксперимент был приостановлен или откачан. | Любой инкремент требует проверки: какой эксперимент затронут, какая метрика превысила threshold. |
| `halcyon_notifications_sent_total` | Counter | `channel=TELEGRAM\|SLACK\|EMAIL`, `status=SENT\|FAILED\|DEDUPLICATED\|RATE_LIMITED` | Количество уведомлений по каналу и результату отправки. | Рост `status=FAILED` указывает на проблемы с конфигурацией канала (неверный токен бота и т.д.). `DEDUPLICATED` и `RATE_LIMITED` — нормальное поведение. |
| `halcyon_experiments_active_total` | Gauge | нет | Текущее количество экспериментов в статусе `RUNNING`. | Неожиданное снижение (без завершения эксперимента) может означать срабатывание guardrail. |
| `halcyon_learnings_total` | Counter | нет | Количество созданных learning-записей (накопленных знаний из завершённых экспериментов). | Метрика роста knowledge base. |

### 3.2 Spring Boot / JVM метрики (автоматические)

| Метрика | Описание |
|---|---|
| `http_server_requests_seconds_count{uri, method, status}` | Количество HTTP-запросов по эндпоинту, методу и статусу ответа. Ключевая метрика для мониторинга latency и error rate. |
| `http_server_requests_seconds_sum{uri, method, status}` | Суммарное время обработки HTTP-запросов. Делите на count для получения средней latency. |
| `jvm_memory_used_bytes{area, id}` | Использование памяти JVM: heap (Eden, Survivor, Old Gen) и non-heap (Metaspace). |
| `jvm_memory_max_bytes{area, id}` | Максимально доступная память JVM. |
| `jvm_threads_live_threads` | Текущее количество живых потоков JVM (включая virtual threads). |
| `jvm_threads_daemon_threads` | Количество демон-потоков. |
| `hikaricp_connections_active{pool}` | Текущее количество активных соединений к PostgreSQL из пула HikariCP. |
| `hikaricp_connections_idle{pool}` | Количество свободных соединений в пуле. |
| `hikaricp_connections_pending{pool}` | Количество запросов, ожидающих соединения. Рост — признак bottleneck на уровне БД. |
| `hikaricp_connections_timeout_total{pool}` | Количество таймаутов получения соединения из пула. |
| `process_cpu_usage` | CPU usage процесса JVM (0.0–1.0). |
| `system_cpu_usage` | Системный CPU usage. |
| `process_uptime_seconds` | Время работы процесса. |
| `logback_events_total{level}` | Количество log-событий по уровню (info, warn, error). |
| `cache_gets_total{name, result}` | Количество запросов к Redis-кэшу: `result=hit` или `result=miss`. |

### 3.3 Примеры запросов

```bash
# Все кастомные метрики платформы
curl -s http://localhost/actuator/prometheus | grep "^halcyon" | grep -v "^#"

# Количество решений по типу
curl -s http://localhost/actuator/prometheus | grep "halcyon_decisions_total"

# HTTP latency по эндпоинтам
curl -s http://localhost/actuator/prometheus | grep "http_server_requests" | grep -v "^#"

# Метрики пула соединений к БД
curl -s http://localhost/actuator/prometheus | grep "hikaricp"

# Использование памяти JVM
curl -s http://localhost/actuator/prometheus | grep "jvm_memory_used"

# Метрики кэша
curl -s http://localhost/actuator/prometheus | grep "cache_gets"
```

### Пример вывода кастомных метрик

```
# HELP halcyon_decisions_total Total number of /decide calls
# TYPE halcyon_decisions_total counter
halcyon_decisions_total{reason="EXPERIMENT"} 287.0
halcyon_decisions_total{reason="DEFAULT"} 45.0

# HELP halcyon_events_ingested_total Total events processed
# TYPE halcyon_events_ingested_total counter
halcyon_events_ingested_total{status="accepted"} 1205.0
halcyon_events_ingested_total{status="rejected"} 12.0
halcyon_events_ingested_total{status="duplicate"} 3.0

# HELP halcyon_guardrails_triggered_total Guardrail triggers fired
# TYPE halcyon_guardrails_triggered_total counter
halcyon_guardrails_triggered_total{action="PAUSE"} 2.0
halcyon_guardrails_triggered_total{action="ROLLBACK"} 0.0

# HELP halcyon_notifications_sent_total Notifications dispatched
# TYPE halcyon_notifications_sent_total counter
halcyon_notifications_sent_total{channel="TELEGRAM",status="SENT"} 8.0
halcyon_notifications_sent_total{channel="TELEGRAM",status="DEDUPLICATED"} 1.0
halcyon_notifications_sent_total{channel="TELEGRAM",status="RATE_LIMITED"} 0.0

# HELP halcyon_experiments_active_total Currently running experiments
# TYPE halcyon_experiments_active_total gauge
halcyon_experiments_active_total 3.0

# HELP halcyon_learnings_total Learning records created
# TYPE halcyon_learnings_total counter
halcyon_learnings_total 5.0
```

---

## 4. Линтинг и форматирование

### Инструменты

| Инструмент | Версия | Назначение |
|---|---|---|
| Spotless | 7.0.2 (Gradle plugin) | Применение и проверка форматирования Java-кода |
| Eclipse Java Formatter | 4.21 | Стандарт форматирования (отступы, переносы строк, организация импортов) |
| Конфигурация | `config/codestyle.xml` | Eclipse code style XML, применяется через Spotless |

### Конфигурация в build.gradle.kts

```kotlin
spotless {
    java {
        encoding("UTF-8")
        importOrder()             // Упорядочивает импорты
        removeUnusedImports()     // Удаляет неиспользуемые импорты
        eclipse("4.21").configFile("${rootDir}/config/codestyle.xml")
    }
}
```

### Команды

```bash
# Проверить форматирование (не изменяет файлы, используется в CI)
./gradlew spotlessCheck

# Автоматически исправить форматирование
./gradlew spotlessApply

# Полная последовательность перед коммитом
./gradlew spotlessApply && ./gradlew build
```

### Когда запускать

- **Перед каждым коммитом**: `./gradlew spotlessApply` — исправляет форматирование на месте.
- **В CI/CD pipeline**: `./gradlew spotlessCheck` — падает при нарушении форматирования (не изменяет код).
- **Перед `./gradlew build`**: без предварительного `spotlessApply` сборка может завершиться с ошибкой `spotlessCheck FAILED`.

> Важно: `spotlessCheck` является частью стандартного `check`-таска Gradle и запускается при `./gradlew build`. Если форматирование нарушено, весь билд завершится неудачей.

---

## 5. Оптимизация хранения и горячих путей

### 5.1 Индексы базы данных

Все индексы определены в Liquibase-миграциях (файлы `src/main/resources/db/changelog/changeset/`).

| Имя индекса | Таблица | Столбцы | Цель |
|---|---|---|---|
| `idx_events_decision_id` | `events` | `decision_id` | Ретроактивная attribution: UPDATE exposure_confirmed=true для событий по decision_id при out-of-order сценарии. |
| `idx_events_subject_experiment` | `events` | `subject_id, experiment_id` | Поиск событий конкретного субъекта в конкретном эксперименте для расчёта метрик в отчёте. |
| `idx_events_type_timestamp` | `events` | `event_type_key, timestamp` | Быстрая фильтрация событий по типу и временному окну: используется в guardrail-проверках (`COUNT WHERE event_type_key=X AND timestamp > now()-window`). |
| `idx_decisions_subject_flag` | `decisions` | `subject_id, flag_key` | Stickiness lookup: поиск существующего решения для пары (subjectId, flagKey) при повторном вызове `/decide`. Это горячий путь — срабатывает при каждом повторном запросе. |
| `idx_experiments_status_flag` | `experiments` | `status, flag_key` | Поиск активного эксперимента при `/decide`: `SELECT WHERE status='RUNNING' AND flag_key=?`. Без этого индекса — full scan таблицы при каждом решении. |
| `idx_guardrail_triggers_experiment` | `guardrail_triggers` | `experiment_id, triggered_at` | Получение истории срабатываний guardrail для конкретного эксперимента (для отчёта и de-duplication проверок). |
| `idx_notification_log_fingerprint` | `notification_log` | `fingerprint, created_at` | Дедупликация уведомлений: проверка, не было ли уже отправлено уведомление с таким же fingerprint в dedupWindow. |
| `idx_audit_experiment` | `event_audit_log` | `experiment_id` | Быстрая фильтрация audit-записей по эксперименту для data quality dashboard. |
| `idx_audit_outcome` | `event_audit_log` | `experiment_id, outcome` | Подсчёт ACCEPTED/REJECTED/DUPLICATE по эксперименту (rejection rate, duplicate rate). |
| `idx_audit_created` | `event_audit_log` | `created_at` | Временная фильтрация audit-записей для retention и отчётов. |

### Почему эти индексы важны

**`/decide` (горячий путь):**

1. `idx_experiments_status_flag` — находит RUNNING-эксперимент для данного flagKey за O(log n).
2. `idx_decisions_subject_flag` — проверяет stickiness (уже ли этот subjectId получал решение) за O(log n).

Без этих двух индексов `/decide` при 10 000 экспериментов и 1 000 000 решений деградировал бы до O(n) sequential scan.

**Отчёты:**

`idx_events_subject_experiment` позволяет агрегировать события конкретного эксперимента без сканирования всей таблицы событий.

**Guardrail-проверки:**

`idx_events_type_timestamp` позволяет `GuardrailEnforcementService` быстро считать количество ошибок за последний час для всех RUNNING-экспериментов одновременно.

### 5.2 Redis-кэш

| Ключ кэша | Содержимое | TTL | Инвалидация |
|---|---|---|---|
| `experiment:config:{flagKey}` | Конфигурация эксперимента (варианты, таргетинг, веса) для данного flagKey | Конфигурируемый TTL | При обновлении эксперимента (`@CacheEvict`) |
| `flag:config:{flagKey}` | Конфигурация флага (defaultValue, valueType, статус) | Конфигурируемый TTL | При обновлении или деактивации флага (`@CacheEvict`) |

**Поведение при cache hit (O(1)):**

`DecisionService` сначала запрашивает Redis. Если конфигурация есть в кэше — ответ формируется без обращения к PostgreSQL. Это критично для `/decide` при высокой нагрузке.

**Поведение при cache miss:**

1. Запрос к PostgreSQL (`idx_experiments_status_flag`).
2. Полученная конфигурация записывается в Redis с TTL.
3. Следующие запросы для этого flagKey обслуживаются из кэша.

**Инвалидация при записи:**

Все мутирующие операции с экспериментами и флагами (`update`, `start`, `pause`, `complete` и т.д.) вызывают `@CacheEvict`, гарантируя, что устаревшая конфигурация не будет использована при следующем решении.

**Отказ Redis:**

При недоступности Redis `DecisionService` деградирует до прямых запросов в PostgreSQL. Функциональность сохраняется, но latency возрастает.

### 5.3 Пагинация и лимиты

- Все list-эндпоинты (`GET /experiments`, `GET /flags`, `GET /metrics`) возвращают постраничный результат (`page`, `size`, `sort`).
- Запросы поиска сортируются по `created_at DESC` для предсказуемого порядка.
- Поиск похожих экспериментов (`learning.findSimilar`) ограничен результатами, предотвращая возврат огромных наборов данных.
- `DataRetentionService` предотвращает неограниченный рост таблиц `events` и `decisions`.

### 5.4 DataRetentionService

```java
@Scheduled(cron = "0 0 3 * * *")   // Ежедневно в 3:00 UTC
public void runRetention() {
    deleteOldDecisions();
    deleteOldEvents();
}
```

| Данные | Срок хранения | Размер батча |
|---|---|---|
| `decisions` | 90 дней | 10 000 строк |
| `events` | 180 дней | 10 000 строк |

**Почему пакетное удаление (batching):**

Удаление миллионов строк одной транзакцией (`DELETE WHERE created_at < cutoff`) создаёт длинную транзакцию, которая блокирует таблицу, увеличивает WAL и может вызвать OOM на репликах. Пакетное удаление по 10 000 строк минимизирует блокировки и даёт PostgreSQL время завершить checkpoint между батчами.

**Почему 3:00 UTC:**

Минимальный трафик в большинстве регионов. Операция read-heavy для `/decide` не конкурирует с DELETE.

---

## 6. Поведение под нагрузкой

### 6.1 /decide

**Redis cache hit (типичный сценарий):**

```
Client → POST /decide
  └── DecisionService
        ├── Redis.get("experiment:config:btn_color") → HIT (O(1))
        ├── Проверка таргетинга в памяти (DSL evaluator)
        ├── Stickiness lookup: Redis/DB (idx_decisions_subject_flag)
        └── Возврат варианта или default
```

**Redis cache miss (первый запрос после деплоя или инвалидации):**

```
Client → POST /decide
  └── DecisionService
        ├── Redis.get("experiment:config:btn_color") → MISS
        ├── DB.findByStatusAndFlagKey("RUNNING", "btn_color") → idx_experiments_status_flag
        ├── Redis.put("experiment:config:btn_color", config, TTL)
        └── ... далее как при cache hit
```

**Virtual threads (Java 21):**

`spring.threads.virtual.enabled=true` позволяет Tomcat обрабатывать каждый HTTP-запрос на отдельном virtual thread без ограничений пула платформенных потоков. При 1000 одновременных запросов к `/decide` каждый из них блокируется на I/O (Redis, PostgreSQL) без потребления платформенного потока — JVM удерживает лишь carrier threads (количество = CPU cores).

**Ограничение:** Единственный инстанс. Горизонтальное масштабирование не предусмотрено в текущей конфигурации. Redis и PostgreSQL — единые точки отказа.

### 6.2 /events

```
Client → POST /events (batch)
  └── EventService.ingest(events)
        ├── Для каждого события:
        │     ├── Проверка eventTypeKey (SELECT из event_types)
        │     ├── Проверка required fields
        │     ├── Dedup: INSERT IGNORE (уникальный индекс на event_id)
        │     └── Ретроактивный UPDATE exposure_confirmed (idx_events_decision_id)
        └── Синхронный коммит транзакции
```

Обработка синхронная. Весь батч обрабатывается в одной транзакции. При большом батче (1000+ событий) транзакция будет долгой. Результат возвращает счётчики `accepted`, `rejected`, `duplicates`.

### 6.3 Guardrails

`GuardrailEnforcementService` работает как `@Scheduled`-задача:

```java
@Scheduled(fixedDelayString = "${guardrail.check.interval-ms:60000}")
public void checkGuardrails() {
    // Для каждого RUNNING эксперимента с guardrails:
    //   SELECT COUNT(*) WHERE event_type_key=X AND timestamp > now()-windowSeconds
    //   Если count > threshold → создать GuardrailTrigger → PAUSE или ROLLBACK
}
```

**Интервал:** по умолчанию 60 000 ms (1 минута). Конфигурируется через `guardrail.check.interval-ms`.

**Не real-time:** Guardrail срабатывает с задержкой до `check.interval-ms`. Если порог превышен в 10:00:01, эксперимент будет приостановлен не ранее 10:01:01.

**Действие ROLLBACK:** Записывается как намерение в `GuardrailTrigger`. Реализация идентична PAUSE (эксперимент переходит в PAUSED), но в записи `GuardrailTrigger.action = ROLLBACK` — для аудита.

### 6.4 Отчёты

```
Client → GET /experiments/{id}/report?from=X&to=Y
  └── ReportService.getReport(experimentId, from, to)
        ├── Получить эксперимент + варианты
        ├── Для каждой метрики:
        │     └── MetricCalculationService.calculate(experimentId, metricKey, variantId, from, to)
        │           └── Native SQL с GROUP BY variant_id (idx_events_subject_experiment + idx_events_type_timestamp)
        └── Собрать ExperimentReportResponse с per-variant breakdown
```

Отчёты — on-demand SQL-агрегации. Нет предвычисленных данных. При миллионах событий без покрытия индексами запросы могут занимать секунды. При нормальном объёме данных (тысячи событий) — миллисекунды.

### 6.5 Уведомления

```
ExperimentLifecycleService.start() → commit транзакции
  └── @TransactionalEventListener(phase = AFTER_COMMIT)
        └── NotificationDispatchService.dispatch(event)
              ├── Найти подходящие NotificationRule (по sourceType, eventType)
              ├── Для каждого правила:
              │     ├── fingerprint = hash(eventType + experimentId)
              │     ├── Dedup check: SELECT FROM notification_log WHERE fingerprint=? AND created_at > now()-dedupWindow
              │     ├── Rate limit check: COUNT FROM notification_log WHERE rule_id=? AND created_at > now()-rateLimitWindow
              │     ├── Если dedup/rate limit → skip (DEDUPLICATED/RATE_LIMITED)
              │     └── channelSender.send() → INSERT INTO notification_log (status=SENT/FAILED)
              └── halcyon_notifications_sent_total.increment(channel, status)
```

**`@TransactionalEventListener(phase = AFTER_COMMIT)`:** Уведомление отправляется только после успешного коммита транзакции. Если транзакция откатится, уведомление не будет отправлено. Это гарантирует, что уведомление `EXPERIMENT_STARTED` не отправится, если старт эксперимента завершился ошибкой.

**Дедупликация по fingerprint:** `fingerprint = SHA-256(eventType + experimentId)`. Если уведомление с таким же fingerprint уже отправлялось в течение `dedupWindowSeconds`, повторная отправка пропускается.

**Rate limiting:** Для каждого правила (`NotificationRule`) считается количество отправок за `rateLimitWindowSeconds`. Если достигнут `rateLimitCount`, дальнейшие уведомления по этому правилу блокируются до конца окна.

**Индекс `idx_notification_log_fingerprint`:** Обеспечивает быстрый поиск при dedup-проверке: `SELECT COUNT(*) FROM notification_log WHERE fingerprint=? AND created_at > ?`.
