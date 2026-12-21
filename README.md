# ИС управления доставкой нефтепродуктов — этап 3

Курсовая работа по дисциплине «Информационные системы», **этап 3**: уровень хранения и уровень
бизнес-логики на основе базы данных этапа 2. Прецеденты UC-01 – UC-03, требования FR-01 – FR-32,
NFR-01 – NFR-06, правила BR-01 – BR-13.

| Часть | Технологии |
|---|---|
| Приложение | Java 17, Spring Boot 3.5 (Spring MVC — REST API, Spring Security, Spring Data JPA / Hibernate) |
| БД | PostgreSQL (скрипты этапа 2: таблицы, триггеры, функции и процедуры PL/pgSQL, индексы, тестовые данные) |
| Сборка и тесты | Gradle, JUnit 5 |

Бизнес-логика доступна через REST API (`/api/*`), каждый прецедент воспроизводится последовательностью
запросов (раздел 3). Веб-интерфейс поверх того же API открывается в корне приложения (http://localhost:8080/):
статические файлы `src/main/resources/static/` без отдельной сборки, вход по тем же учётным записям,
экраны зависят от роли. Интерфейс рассчитан на экраны от 1024px, мобильной версии нет.

### Задание этапа 3 и где это сделано

| Пункт задания | Где |
|---|---|
| 1. Диаграмма классов общей архитектуры | [`docs/architecture.md`](docs/architecture.md) |
| 2. Уровень хранения на основе БД этапа 2 | пакеты `repository` (репозитории Spring Data JPA) и `entity`; схема БД — `db/` (скрипты этапа 2 без изменений; приложение схему не создаёт и не меняет, а работает с уже созданной) |
| 3. Использование функций/процедур PL/pgSQL этапа 2 | методы репозиториев с `@Query(nativeQuery = true)` вызывают `check_trip_plan`, `available_trucks`, `approve_trip`, `admit_discharge`, `accept_delivery`, `resolve_deviation`, `complete_trip` (таблица в `docs/architecture.md`). Проверки, которые они выполняют, в Java не повторяются: например, кандидат плана принимается, только если `check_trip_plan` не нашла нарушений |
| 4. Уровень бизнес-логики по бизнес-процессам этапа 1 | пакет `service`: `RequestService`, `PlannerService` (UC-01), `TripService` (UC-02), `DeviationService` (UC-03), `AuditService` |

---

## 1. Запуск

### Локальный тест в Docker (нужен только Docker)

Приложение и PostgreSQL собираются и запускаются одной командой (`Dockerfile` + `docker-compose.yml`):

```powershell
docker compose up -d --build
```

API доступно на http://localhost:8080/api (первая сборка — несколько минут, приложение стартует
после готовности БД). Проверка: `GET http://localhost:8080/api/auth/me` с логином `dispatch1` / `password`.

**Сброс к исходным данным** (чтобы пройти сценарии заново) — удалить данные и запустить снова:

```powershell
docker compose down -v
```

```powershell
docker compose up -d
```

Если порт 8080 занят, приложение можно опубликовать на другом: `$env:APP_PORT=8081; docker compose up -d`
(в `api/scenarios.http` тогда `@api = http://localhost:8081/api`).

Логи приложения: `docker compose logs -f app`. После изменения кода — снова `docker compose up -d --build`.

* PostgreSQL доступен и с хоста: порт **5433**, БД `fuel`, пользователь/пароль `fuel`.
* При первом запуске (пустой том БД) PostgreSQL создаёт схему `fuel_delivery` и выполняет в ней скрипты
  этапа 2 `db/01…05` (`docker/init-db.sh`, каждый скрипт — одна транзакция) — в том числе заполняет тестовые данные.
  Даты в тестовых данных считаются **от дня первого запуска** («вчера», «сегодня», «завтра»), время — по Москве.

### Без Docker для приложения

Нужен JDK 17+. База — из компоуза (`docker compose up -d db`) или своя PostgreSQL, в которой уже выполнены
скрипты `db/01…05` (на порту 5433, схема `fuel_delivery`, либо свои параметры подключения):

```powershell
.\gradlew.bat bootJar
```

```powershell
java -jar build\libs\app.jar
```

Если запущен и контейнер `app`, сначала остановите его (`docker compose stop app`) — он занимает порт 8080.
Тесты: `.\gradlew.bat test`.

Параметры подключения задаются переменными окружения: `DB_URL`, `DB_USER`, `DB_PASSWORD`,
`PORT` (по умолчанию 8080). Схема задаётся параметром `currentSchema` в `DB_URL`.

### Развёртывание на Helios (NFR-01)

Приложение работает с БД этапа 2, уже созданной в схеме пользователя (`sXXXXXX` в базе `studs`);
в базе ничего не создаёт и не меняет.

```bash
scp -P 2222 build/libs/app.jar sXXXXXX@helios.cs.ifmo.ru:~/fuel-app.jar
ssh -p 2222 sXXXXXX@helios.cs.ifmo.ru
PORT=24781 DB_URL="jdbc:postgresql://pg:5432/studs?currentSchema=sXXXXXX&stringtype=unspecified" \
DB_USER=sXXXXXX DB_PASSWORD="$(grep -m1 sXXXXXX ~/.pgpass | cut -d: -f5)" \
nohup java -Xmx512m -Duser.timezone=Europe/Moscow -jar ~/fuel-app.jar > ~/fuel-app.log 2>&1 & echo $! > ~/fuel-app.pid
```

* `-Xmx512m` обязателен: без него JVM на helios пытается зарезервировать ~30 ГБ и не стартует.
* Остановить: `kill $(cat ~/fuel-app.pid)`, лог — `~/fuel-app.log`.
* Доступ с локальной машины — через туннель `ssh -p 2222 -L 24781:localhost:24781 sXXXXXX@helios.cs.ifmo.ru`,
  затем http://localhost:24781/api.
* Данные на helios — свои (не тестовые из `db/05_data.sql`), поэтому сценарии раздела 3 рассчитаны на
  локальный стенд с чистой базой.

---

## 2. Тестовые пользователи

Аутентификация — HTTP Basic, пароль у всех — `password` (хранится хешем BCrypt, NFR-05).

| Логин | Роль | Привязка |
|---|---|---|
| `admin` | администратор | — |
| `dispatch1`, `dispatch2` | диспетчер | — |
| `station1` … `station6` | оператор АЗС | АЗС № 1 … № 6 |
| `depot1` | оператор нефтебазы | Нефтебаза «Северная» |
| `depot2` | оператор нефтебазы | Нефтебаза «Южная» |
| `driver1` … `driver5` | водитель | — |

### Что есть в исходных данных

| Объект | Состояние | Используется в сценарии |
|---|---|---|
| Заявка № 8 (АЗС № 6, завтра: ДТ 8000–10000 л, АИ-92 4000–6000 л) | подана | UC-01 |
| Заявка № 9 (АЗС № 1, послезавтра: АИ-98 3000–5000 л) | подана | UC-01 (А2) |
| Заявка № 10 (АЗС № 2) | черновик | UC-01 (шаги 1–3) |
| Рейс № 3 (завтра, бензовоз Е303КХ178, водитель driver3, нефтебаза «Южная», АЗС № 5 → № 6) | утверждён | UC-02 |
| Рейс № 4 (сегодня, бензовоз К404МН178, водитель driver4, АЗС № 5) с открытым отклонением № 3 | приостановлен | UC-03 |
| Рейсы № 1, 5, 6 | завершены | история |
| Рейс № 2 | выполняется | пример дозированного отпуска |

---

## 3. Воспроизведение прецедентов

Файл [`api/scenarios.http`](api/scenarios.http) (HTTP Client IntelliJ IDEA) проходит UC-01 – UC-03 по диаграммам
прецедентов: каждому прецеденту актёра соответствует один вызов API (или несколько подряд, если операция
состоит из шагов). Прецеденты «Проверить …», «Пересчитать …», «Приостановить …» подключены через «include» —
их выполняют триггеры и функции/процедуры БД внутри вызова.

Запуск на **чистой базе** (см. «Сброс к исходным данным»): в IDEA — *Run All Requests in File*. Номера заявки,
рейса, загрузок, поставок и отклонения берутся из ответов.

| Прецедент на диаграмме | Актёр | Запрос |
|---|---|---|
| **UC-01** Создать и подать заявку | оператор АЗС `station1` | `POST /api/requests`, `POST /api/requests/{id}/submit` |
| Актуализировать объём резервуара | оператор АЗС | `PUT /api/tanks/{id}/measurement` |
| Выбрать заявки для планирования | диспетчер `dispatch1` | `GET /api/requests?status=submitted` |
| Сформировать план рейса | диспетчер | `POST /api/trips/plan` (проверка — `check_trip_plan`) |
| Утвердить план рейса | диспетчер | `POST /api/trips/{id}/approve` (процедура `approve_trip`) |
| **UC-02** Зарегистрировать загрузку | оператор нефтебазы `depot1` | `POST /api/trips/{id}/start-loading`, `PUT /api/trips/{id}/loads/{loadId}`, `POST /api/trips/{id}/confirm-loading`; выезд — `POST /api/trips/{id}/depart` (водитель) |
| Отметить прибытие на АЗС | водитель `driver1` | `POST /api/stops/{id}/arrive` |
| Зарегистрировать слив топлива | водитель, оператор АЗС | `POST /api/deliveries/{id}/admit` (процедура `admit_discharge`), `/start`, `/finish` |
| Подтвердить приёмку топлива | оператор АЗС | `POST /api/deliveries/{id}/accept` (процедура `accept_delivery`) |
| Завершить рейс | диспетчер | `POST /api/trips/{id}/complete` (процедура `complete_trip`) |
| **UC-03** Зарегистрировать отклонение | оператор АЗС | `POST /api/deviations` (рейс приостанавливается) |
| Выбрать решение по отклонению | диспетчер | `POST /api/deviations/{id}/preview` (пересчёт `resolve_deviation` без сохранения) |
| Утвердить допустимое решение | диспетчер | `POST /api/deviations/{id}/decide` (процедура `resolve_deviation`) |
| Зарегистрировать результат действий | водитель | `POST /api/deviations/{id}/result` |
| Закрыть отклонение | диспетчер | `POST /api/deviations/{id}/close` |

Ошибки бизнес-правил возвращаются как `{"message": "...", "reasons": [...]}` с кодом 400/403/404/422;
сообщения триггеров и процедур БД передаются клиенту как есть.

---

## 4. Соответствие требованиям

| Требование | Где реализовано |
|---|---|
| FR-01 вход | `SecurityConfig` (HTTP Basic), `AppUserRepository.findAccount`, `GET /api/auth/me` |
| FR-02 права на каждой операции | `@PreAuthorize` в контроллерах + проверки принадлежности АЗС/нефтебазы/рейса в сервисах |
| FR-03, FR-04 справочники, роли | контроллеры справочников + `CatalogService`, `TruckService`, `TankService`, `UserController` (`admin`); триггер `check_user_role` |
| FR-05 – FR-07 заявки, замер резервуара | `RequestService`, `TankController.measure` |
| FR-08 – FR-14 планирование | `PlannerService`: функции `available_trucks`, `check_trip_plan` (внутри — `fill_allowed`) |
| FR-15, FR-16 утверждение, занятость машины | процедура `approve_trip`, триггер `check_trip` |
| FR-17 – FR-25 загрузка, слив | `TripService`: триггеры `check_compartment_load`, `check_delivery`, `update_load_rest`, процедура `admit_discharge` |
| FR-26 – FR-28 отклонения | `DeviationService`: процедура `resolve_deviation` |
| FR-29, FR-30 приёмка, исполнение заявки | процедура `accept_delivery`, `RequestLineRepository.findDtosByRequest` |
| FR-31 завершение рейса | процедура `complete_trip` |
| FR-32 состояние и история | журнал `operation_log` (триггер `log_change`), поле `history` в карточках заявки и рейса |
| NFR-03 время планирования | перебор ограничен (≤ 5 порядков АЗС на машину, ≤ 20 000 узлов распределения) |
| NFR-04 атомарность | каждая операция — одна транзакция (`@Transactional`), процедуры БД |
| NFR-05 хеши паролей | BCrypt |
| NFR-06 сохранность | PostgreSQL |

## 5. Структура

```
src/main/java/ru/itmo/fuel/
  controller/   REST API (уровень представления); принимает и возвращает только DTO
  dto/          DTO запросов и ответов API (record)
  security/     вход (HTTP Basic) и роли
  service/      бизнес-логика: заявки, планирование, рейсы, отклонения, журнал
  repository/   уровень хранения: репозитории Spring Data JPA; нативные @Query — сложные выборки и вызовы функций/процедур PL/pgSQL
  entity/       JPA-сущности таблиц БД; таблицы связей (depot_product, compartment_product,
                compartment_axle_load) — коллекции @ElementCollection внутри Depot и Compartment
  config/       обработка ошибок, сериализация JSON
db/              скрипты БД этапа 2 (таблицы, триггеры, функции, индексы, тестовые данные)
docker/          инициализация БД локального стенда
src/test/java/  JUnit-тесты распределения по отсекам
docs/           диаграмма классов и описание архитектуры
api/            пошаговые запросы сценариев (HTTP Client)
```
