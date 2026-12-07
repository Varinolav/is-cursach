# Архитектура системы (этап 3)

Трёхуровневое приложение Spring Boot поверх базы данных этапа 2:

| Уровень | Пакет | Назначение |
|---|---|---|
| Представление (REST API) | `controller`, `security` | приём HTTP-запросов, аутентификация, проверка роли (`@PreAuthorize`) |
| Бизнес-логика | `service` | прецеденты UC-01 – UC-03: права участников, переходы состояний, планирование, транзакции |
| Хранение | `repository`, `entity` | доступ к PostgreSQL: JPA-сущности и репозитории Spring Data; простые операции — производные методы (`findBy…`, `save`), сложные выборки и вызовы функций/процедур PL/pgSQL — нативные `@Query` |
| База данных | `db/migration` | таблицы, триггеры, функции и процедуры этапа 2 (Flyway, V1–V5) |

Правила BR-01 – BR-13 проверяются в БД: триггерами при изменении данных и функциями/процедурами
`check_trip_plan`, `approve_trip`, `admit_discharge`, `accept_delivery`, `resolve_deviation`,
`complete_trip`, `available_trucks`. Уровень хранения вызывает их, а не заменяет собственной реализацией.
Каждая из них вызывается ровно в одном месте — в методе репозитория с `@Query(nativeQuery = true)`
(см. таблицу ниже), например:

```java
@Modifying
@Query(value = "CALL approve_trip(:tripId)", nativeQuery = true)
void approveTrip(int tripId);
```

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
        +userDetailsService(AppUserRepository)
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
    class JpaRepository~T, ID~ {
        <<interface Spring Data>>
        +findById(id) / findAll() / save(T) / deleteById(id)
    }
    class TripRepository {
        <<interface>>
        +checkTripPlan(tripId) check_trip_plan
        +approveTrip(tripId) approve_trip
        +completeTrip(tripId, residual) complete_trip
        +findTrips / findDetails / setStatus / markStarted ...
    }
    class DeliveryRepository {
        <<interface>>
        +admitDischarge(id) admit_discharge
        +acceptDelivery(id, volume) accept_delivery
        +findWithTrip / findByStop / startDischarge / finishDischarge ...
    }
    class DeviationRepository {
        <<interface>>
        +resolveDeviation(id, decision, volume) resolve_deviation
        +findAllWithTrip / countByTripIdAndStatus / setResult / close
    }
    class TruckRepository {
        <<interface>>
        +findAvailable(from, to) available_trucks
        +findAvailableIds(from, to) available_trucks
        +findAllWithParameters()
    }
    class OtherRepositories {
        <<interface>>
        TripStop, CompartmentLoad, FuelRequest, RequestLine, Tank,
        DepotProduct, AppUser, OperationLog, Compartment, Station, ...
    }
    class Entities {
        <<entity>>
        Trip, TripStop, CompartmentLoad, Delivery, Deviation, OperationLog,
        FuelRequest, RequestLine, Tank, Station, Depot, Product, Truck, ...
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
    TankController --> OtherRepositories
    CrudController <|-- ReferenceControllers
    ReferenceControllers --> OtherRepositories
    ReferenceControllers --> TruckRepository
    SecurityConfig --> OtherRepositories
    SecurityConfig ..> CurrentUser

    RequestService --> OtherRepositories
    RequestService --> DeliveryRepository
    RequestService --> AuditService
    PlannerService --> TripRepository
    PlannerService --> TruckRepository
    PlannerService --> OtherRepositories
    PlannerService --> AuditService
    TripService --> TripRepository
    TripService --> DeliveryRepository
    TripService --> DeviationRepository
    TripService --> OtherRepositories
    TripService --> AuditService
    DeviationService --> DeviationRepository
    DeviationService --> DeliveryRepository
    DeviationService --> TripService
    DeviationService --> AuditService
    AuditService --> OtherRepositories
    RequestService ..> BusinessException
    TripService ..> BusinessException
    DeviationService ..> BusinessException
    PlannerService ..> BusinessException

    JpaRepository <|-- TripRepository
    JpaRepository <|-- DeliveryRepository
    JpaRepository <|-- DeviationRepository
    JpaRepository <|-- TruckRepository
    JpaRepository <|-- OtherRepositories
    JpaRepository ..> Entities
    TripRepository --> PlPgSql
    DeliveryRepository --> PlPgSql
    DeviationRepository --> PlPgSql
    TruckRepository --> PlPgSql
    PlPgSql ..> Triggers
```

## Где вызываются функции и процедуры этапа 2

| Функция / процедура | Метод репозитория | Бизнес-операция |
|---|---|---|
| `available_trucks` | `TruckRepository.findAvailableIds`, `TruckRepository.findAvailable` | подбор бензовоза при планировании (FR-09, FR-16) |
| `check_trip_plan` | `TripRepository.checkTripPlan` | проверка кандидата плана (FR-12, FR-13), выезд после загрузки, движение после слива |
| `fill_allowed` | вызывается внутри `check_trip_plan` | допустимые объёмы в отсеке (BR-05, BR-06) |
| `approve_trip` | `TripRepository.approveTrip` | утверждение плана (FR-15) |
| `admit_discharge` | `DeliveryRepository.admitDischarge` | допуск к сливу (FR-22) |
| `accept_delivery` | `DeliveryRepository.acceptDelivery` | приёмка топлива (FR-29, FR-30) |
| `resolve_deviation` | `DeviationRepository.resolveDeviation` | пересчёт и решение по отклонению (FR-27, FR-28) |
| `complete_trip` | `TripRepository.completeTrip` | завершение рейса (FR-31) |

Триггеры срабатывают сами при изменении таблиц: `check_trip` (пересечение рейсов, FR-16),
`check_compartment_load` и `check_delivery` (продукты, вместимость, BR-13), `update_load_rest` (остаток в отсеке,
FR-25), `log_change` (журнал операций, FR-32; автора задаёт `OperationLogRepository.setSessionUser`).

## Транзакции

Каждый изменяющий метод сервиса помечен `@Transactional`: проверки, вызовы процедур и изменения данных
одной операции выполняются атомарно (NFR-04). Особые случаи:

* `PlannerService.tryCandidate` — каждый кандидат плана записывается в отдельной транзакции
  (`REQUIRES_NEW`) и проверяется `check_trip_plan`; недопустимый кандидат откатывается.
* `DeviationService.preview` — решение применяется процедурой `resolve_deviation` в транзакции,
  которая всегда откатывается: диспетчер видит пересчитанный план без сохранения.
