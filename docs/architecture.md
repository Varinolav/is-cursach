# Архитектура системы (этап 3)

Трёхуровневое приложение Spring Boot поверх базы данных этапа 2:

| Уровень | Пакет | Назначение |
|---|---|---|
| Представление (REST API) | `controller`, `security` | приём HTTP-запросов, аутентификация, проверка роли (`@PreAuthorize`) |
| Бизнес-логика | `service` | прецеденты UC-01 – UC-03: права участников, переходы состояний, планирование, транзакции |
| Хранение | `repository`, `entity` | доступ к PostgreSQL: JPA-репозитории справочников и заявок, DAO с SQL-запросами и вызовами функций/процедур PL/pgSQL |
| База данных | `db/migration` | таблицы, триггеры, функции и процедуры этапа 2 (Flyway, V1–V5) |

Правила BR-01 – BR-13 проверяются в БД: триггерами при изменении данных и функциями/процедурами
`check_trip_plan`, `approve_trip`, `admit_discharge`, `accept_delivery`, `resolve_deviation`,
`complete_trip`, `available_trucks`. Уровень хранения вызывает их, а не заменяет собственной реализацией.
Каждая из них вызывается ровно в одном месте — в DAO (см. таблицу ниже).

## Диаграмма классов

```mermaid
classDiagram
    direction TB

    %% ---------- представление ----------
    class RequestController {
        +list(status)
        +get(id)
        +create(RequestDto)
        +update(id, RequestDto)
        +submit(id)
        +cancel(id)
    }
    class TripController {
        +plan(PlanDto)
        +approve(id) / cancel(id)
        +startLoading(id) / setActualVolume(id, loadId, volume) / confirmLoading(id)
        +depart(id) / arrive(stopId)
        +admit(deliveryId) / startDischarge(deliveryId) / finishDischarge(deliveryId, volume)
        +accept(deliveryId, volume)
        +complete(id, residualAction)
    }
    class DeviationController {
        +list()
        +register(DeviationDto)
        +preview(id, DecisionDto)
        +decide(id, DecisionDto)
        +result(id, text)
        +close(id)
    }
    class TankController {
        +measure(id, Measurement)
    }
    class CrudController~T~ {
        <<abstract>>
        +list() / get(id) / create(T) / update(id, T) / delete(id)
    }
    class ReferenceControllers {
        <<справочники>>
        Product, Depot, Station, Compartment, AxleGroup,
        CompartmentFillRule, Link, Truck, User
    }
    class SecurityConfig {
        +filterChain(HttpSecurity)
        +userDetailsService(UserDao)
    }
    class CurrentUser {
        <<record>>
        id, login, role, stationId, depotId
        +is(role) boolean
    }

    %% ---------- бизнес-логика ----------
    class RequestService {
        +list(user, status)
        +get(user, id)
        +create(user, dto)
        +update(user, id, dto)
        +submit(user, id)
        +cancel(user, id)
    }
    class PlannerService {
        +plan(user, PlanDto) tripId
        -buildRoutes()
        -allocate(truck, lines) boolean
        -tryCandidate() Attempt
    }
    class TripService {
        +approve(user, id)
        +cancel(user, id)
        +startLoading / setActualVolume / confirmLoading
        +depart / arrive
        +admit / startDischarge / finishDischarge
        +accept(user, deliveryId, volume)
        +complete(user, id, residualAction)
        +isParticipant(user, trip) boolean
    }
    class DeviationService {
        +register(user, dto)
        +preview(user, id, dto)
        +decide(user, id, dto)
        +result(user, id, text)
        +close(user, id)
    }
    class AuditService {
        +setUser(userId)
        +history(entityType, id)
    }
    class BusinessException {
        status, reasons
    }

    %% ---------- хранение ----------
    class TripDao {
        +checkTripPlan(tripId)
        +approveTrip(tripId)
        +admitDischarge(deliveryId)
        +acceptDelivery(deliveryId, volume)
        +completeTrip(tripId, residualAction)
        +findTrip / findDelivery / findStops / findLoads ...
        +setStatus / startTrip / cancelTrip / markArrival ...
    }
    class DeviationDao {
        +resolveDeviation(id, decision, volume)
        +findAll / findById / insert / setResult / close
    }
    class PlannerDao {
        +availableTrucks(from, to)
        +findRequestLines / findCompartments / findLoadingRanges ...
        +insertDraftTrip / insertStop / insertLoad / insertDelivery
    }
    class RequestDao {
        +findRequests / findRequestDetails / findLinesWithProgress / findDeliveries
    }
    class TruckDao {
        +availableTrucks(from, to)
        +findAllWithParameters()
    }
    class UserDao {
        +findByLogin(login)
        +findActiveDrivers / findAllWithRoles
    }
    class AuditDao {
        +setSessionUser(userId)
        +findHistory(entityType, id)
    }
    class JpaRepositories {
        <<interface>>
        FuelRequestRepository, RequestLineRepository, TankRepository,
        TruckRepository, TruckParametersRepository, StationRepository, ...
    }
    class Entities {
        <<entity>>
        FuelRequest, RequestLine, Tank, Station, Depot, Product,
        Truck, TruckParameters, Compartment, CompartmentFillRule, ...
    }

    %% ---------- база данных ----------
    class PlPgSql {
        <<PostgreSQL: функции и процедуры этапа 2>>
        check_trip_plan(trip_id)
        available_trucks(from, to)
        fill_allowed(compartment, purpose, volume)
        approve_trip(trip_id)
        admit_discharge(delivery_id)
        accept_delivery(delivery_id, volume)
        resolve_deviation(id, decision, volume)
        complete_trip(trip_id, residual)
    }
    class Triggers {
        <<PostgreSQL: триггеры этапа 2>>
        check_trip, check_compartment_load, check_delivery,
        update_load_rest, check_user_role, log_change
    }

    RequestController --> RequestService
    TripController --> TripService
    TripController --> PlannerService
    DeviationController --> DeviationService
    TankController --> JpaRepositories
    CrudController <|-- ReferenceControllers
    ReferenceControllers --> JpaRepositories
    ReferenceControllers --> TruckDao
    ReferenceControllers --> UserDao
    SecurityConfig --> UserDao
    SecurityConfig ..> CurrentUser

    RequestService --> JpaRepositories
    RequestService --> RequestDao
    RequestService --> AuditService
    PlannerService --> PlannerDao
    PlannerService --> TripDao
    PlannerService --> AuditService
    TripService --> TripDao
    TripService --> AuditService
    DeviationService --> DeviationDao
    DeviationService --> TripService
    DeviationService --> AuditService
    AuditService --> AuditDao
    RequestService ..> BusinessException
    TripService ..> BusinessException
    DeviationService ..> BusinessException
    PlannerService ..> BusinessException

    JpaRepositories --> Entities
    TripDao --> PlPgSql
    DeviationDao --> PlPgSql
    PlannerDao --> PlPgSql
    TruckDao --> PlPgSql
    PlPgSql ..> Triggers
```

## Где вызываются функции и процедуры этапа 2

| Функция / процедура | Метод уровня хранения | Бизнес-операция |
|---|---|---|
| `available_trucks` | `PlannerDao.availableTrucks`, `TruckDao.availableTrucks` | подбор бензовоза при планировании (FR-09, FR-16) |
| `check_trip_plan` | `TripDao.checkTripPlan` | проверка кандидата плана (FR-12, FR-13), выезд после загрузки, движение после слива |
| `fill_allowed` | вызывается внутри `check_trip_plan` | допустимые объёмы в отсеке (BR-05, BR-06) |
| `approve_trip` | `TripDao.approveTrip` | утверждение плана (FR-15) |
| `admit_discharge` | `TripDao.admitDischarge` | допуск к сливу (FR-22) |
| `accept_delivery` | `TripDao.acceptDelivery` | приёмка топлива (FR-29, FR-30) |
| `resolve_deviation` | `DeviationDao.resolveDeviation` | пересчёт и решение по отклонению (FR-27, FR-28) |
| `complete_trip` | `TripDao.completeTrip` | завершение рейса (FR-31) |

Триггеры срабатывают сами при изменении таблиц: `check_trip` (пересечение рейсов, FR-16),
`check_compartment_load` и `check_delivery` (продукты, вместимость, BR-13), `update_load_rest` (остаток в отсеке,
FR-25), `log_change` (журнал операций, FR-32; автора задаёт `AuditDao.setSessionUser`).

## Транзакции

Каждый изменяющий метод сервиса помечен `@Transactional`: проверки, вызовы процедур и изменения данных
одной операции выполняются атомарно (NFR-04). Особые случаи:

* `PlannerService.tryCandidate` — каждый кандидат плана записывается в отдельной транзакции
  (`REQUIRES_NEW`) и проверяется `check_trip_plan`; недопустимый кандидат откатывается.
* `DeviationService.preview` — решение применяется процедурой `resolve_deviation` в транзакции,
  которая всегда откатывается: диспетчер видит пересчитанный план без сохранения.
