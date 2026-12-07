# Архитектура системы (этап 3)

Трёхуровневое приложение Spring Boot поверх базы данных этапа 2:

| Уровень | Пакет | Назначение |
|---|---|---|
| Представление (REST API) | `controller`, `security`, `dto` | приём HTTP-запросов, аутентификация, проверка роли (`@PreAuthorize`); контроллеры принимают и возвращают только DTO (record), сущности наружу не отдаются |
| Бизнес-логика | `service` | прецеденты UC-01 – UC-03: права участников, переходы состояний, планирование, транзакции |
| Хранение | `repository`, `entity` | доступ к PostgreSQL: JPA-сущности и репозитории Spring Data; простые операции — производные методы (`findBy…`, `save`), выборки для API — JPQL-запросы с `SELECT new …Dto(…)`, вызовы функций/процедур PL/pgSQL — нативные `@Query` |
| База данных | `db/` | таблицы, триггеры, функции и процедуры этапа 2 (скрипты 01–05); создаются заранее, приложение схему не меняет (`ddl-auto: none`) |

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
        +list(status) List~RequestSummaryDto~
        +get(id) RequestDetailsDto
        +create(RequestInput) IdDto
        +update(id, RequestInput)
        +submit(id)
        +cancel(id)
    }
    class TripController {
        +list() List~TripSummaryDto~
        +get(id) TripDetailsDto
        +plan(PlanInput) PlanResultDto
        +approve(id) / cancel(id)
        +startLoading(id) / setActualVolume(id, loadId, volume) / confirmLoading(id)
        +depart(id) / arrive(stopId)
        +admit(deliveryId) / startDischarge(deliveryId) / finishDischarge(deliveryId, VolumeInput) DischargeResultDto
        +accept(deliveryId, volume)
        +complete(id, residualAction)
    }
    class DeviationController {
        +list() List~DeviationDto~
        +register(DeviationInput) IdDto
        +preview(id, DecisionInput) PreviewDto
        +decide(id, DecisionInput)
        +result(id, ResultInput)
        +close(id)
    }
    class TankController {
        +list() / create / update / delete
        +measure(id, MeasurementInput) TankDto
    }
    class ReferenceControllers {
        <<справочники>>
        Product, Depot, Station, Compartment, AxleGroup, CompartmentFillRule:
        +list() List~XDto~ / create(XDto) / update(id, XDto) / delete(id)
    }
    class TruckController {
        +list() List~TruckDto~
        +available(from, to) List~AvailableTruckDto~
        +create / update / delete
    }
    class UserController {
        +me() CurrentUserDto
        +roles() / drivers() / list() / create(UserInput) / update(id, UserInput)
    }
    class Dto {
        <<record: dto>>
        RequestSummaryDto, RequestDetailsDto, TripSummaryDto, TripDetailsDto,
        DeliveryDto, DeviationDto, PreviewDto, ProductDto, DepotDto, ...
        RequestInput, PlanInput, DeviationInput, DecisionInput, ...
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
        +plan(user, PlanInput) PlanResultDto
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
    class CatalogService {
        +products / depots / stations / axleGroups / compartments / fillRules
        +saveX(id, XDto) / deleteX(id)
    }
    class TankService {
        +list() / save(id, TankDto) / delete(id)
        +measure(user, id, MeasurementInput)
    }
    class TruckService {
        +list() / available(from, to) / save(id, TruckDto) / delete(id)
    }
    class UserService {
        +me(user) / roles() / drivers() / list()
        +create(UserInput) / update(id, UserInput)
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
        +findSummaries() List~TripSummaryDto~ / setStatus / markStarted ...
    }
    class DeliveryRepository {
        <<interface>>
        +admitDischarge(id) admit_discharge
        +acceptDelivery(id, volume) accept_delivery
        +findDtosByStop() List~DeliveryDto~ / findPreviewByTrip / startDischarge ...
    }
    class DeviationRepository {
        <<interface>>
        +resolveDeviation(id, decision, volume) resolve_deviation
        +findAllDtos() List~DeviationDto~ / countByTripIdAndStatus / setResult / close
    }
    class TruckRepository {
        <<interface>>
        +findAvailable(from, to) available_trucks
        +findAvailableIds(from, to) available_trucks
        +findAllDtos() List~TruckDto~
    }
    class OtherRepositories {
        <<interface>>
        TripStop, CompartmentLoad, FuelRequest, RequestLine, Tank,
        Depot, AppUser, OperationLog, Compartment, Station, ...
    }
    class Entities {
        <<entity>>
        Trip, TripStop, CompartmentLoad, Delivery, Deviation, OperationLog,
        FuelRequest, RequestLine, Tank, Station, Depot, Product, Truck, ...
        Depot.stock, Compartment.productIds, Compartment.axleLoadShares — @ElementCollection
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
    TankController --> TankService
    ReferenceControllers --> CatalogService
    TruckController --> TruckService
    UserController --> UserService
    RequestController ..> Dto
    TripController ..> Dto
    DeviationController ..> Dto
    ReferenceControllers ..> Dto
    CatalogService --> OtherRepositories
    TankService --> OtherRepositories
    TruckService --> TruckRepository
    UserService --> OtherRepositories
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
    TripRepository ..> Dto
    DeliveryRepository ..> Dto
    DeviationRepository ..> Dto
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

## DTO и таблицы связей

* Контроллеры не возвращают сущности: ответы — record-классы пакета `dto` (`…Dto`), тела запросов —
  `…Input`. Списки и карточки собираются JPQL-запросами с конструктором DTO, например
  `SELECT new ru.itmo.fuel.dto.TripSummaryDto(…) FROM Trip t JOIN Truck tk ON tk.id = t.truckId …`.
* Таблицы связей без собственного смысла не имеют отдельных сущностей и составных ключей:
  `depot_product` — `Map<Integer, BigDecimal> Depot.stock`, `compartment_product` —
  `Set<Integer> Compartment.productIds`, `compartment_axle_load` — `Map<Integer, BigDecimal>
  Compartment.axleLoadShares` (`@ElementCollection`).
