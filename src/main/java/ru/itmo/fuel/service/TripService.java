package ru.itmo.fuel.service;

import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.itmo.fuel.dto.*;
import ru.itmo.fuel.entity.*;
import ru.itmo.fuel.repository.*;
import ru.itmo.fuel.security.CurrentUser;

import java.math.BigDecimal;
import java.util.*;
import java.util.function.Predicate;

/**
 * Рейсы: просмотр, утверждение (UC-01) и исполнение — загрузка, выезд, прибытие, допуск,
 * слив, приёмка, завершение (UC-02). Правила BR-xx проверяются триггерами и процедурами БД,
 * которые вызывают репозитории; здесь — права участников и допустимость переходов состояний.
 */
@Service
@RequiredArgsConstructor
public class TripService {
    private final TripRepository trips;
    private final TripStopRepository stops;
    private final CompartmentLoadRepository loads;
    private final DeliveryRepository deliveries;
    private final DeviationRepository deviations;
    private final FuelRequestRepository requests;
    private final TankRepository tanks;
    private final RequestLineRepository requestLines;
    private final DepotRepository depots;
    private final TruckRepository trucks;
    private final TruckParametersRepository truckParameters;
    private final AppUserRepository users;
    private final AuditService audit;

    /** Поставка вместе с рейсом, АЗС и резервуаром — для проверки прав и состояния. */
    private record DeliveryContext(Delivery delivery, int tripId, int stationId, Tank tank) {
    }

    // ---------- просмотр ----------

    /** Рейсы, доступные пользователю: диспетчер — все, остальные — только связанные с ними. */
    public List<TripSummaryDto> list(CurrentUser user, boolean activeOnly) {
        boolean all = user.is(CurrentUser.DISPATCHER) || user.is(CurrentUser.ADMIN);
        List<TripSummaryDto> result = trips.findSummaries(all, user.depotId(), user.id(), user.stationId(), activeOnly);
        // участники получают рейс только после утверждения плана (UC-01, шаг 8)
        return all ? result : result.stream().filter(t -> !"draft".equals(t.status())).toList();
    }

    /** Карточка рейса: план загрузки, остановки и поставки, отклонения, проверка плана, история (FR-32). */
    public TripDetailsDto get(CurrentUser user, int id) {
        Trip trip = trip(id);
        checkAccess(user, trip);
        Truck truck = trucks.findById(trip.getTruckId()).orElseThrow();
        TruckParameters params = truckParameters.findById(trip.getTruckId()).orElseThrow();
        AppUser driver = users.findById(trip.getDriverId()).orElseThrow();
        Depot depot = depots.findById(trip.getDepotId()).orElseThrow();
        List<TripStopDto> stopList = stops.findDtosByTrip(id).stream()
                .map(stop -> stop.withDeliveries(deliveries.findDtosByStop(stop.id())))
                .toList();
        return new TripDetailsDto(trip.getId(), trip.getStatus(), trip.getPlannedStart(), trip.getPlannedEnd(),
                trip.getActualStart(), trip.getActualEnd(), trip.getResidualAction(),
                truck.getId(), truck.getRegNumber(), params.getHasPump(), params.getHasMeter(),
                params.getCurbMass(), params.getMaxGrossMass(),
                driver.getId(), driver.getFullName(), depot.getId(), depot.getName(),
                loads.findDtosByTrip(id), stopList, deviations.findDtosByTrip(id), trips.checkTripPlan(id),
                audit.history("trip", id));
    }

    // ---------- UC-01: утверждение и отмена ----------

    /**
     * Утверждение плана (FR-15). Перед вызовом процедуры approve_trip повторно проверяется актуальность
     * данных: машина доступна, заявки не отменены, объёмы помещаются в резервуары, продукт есть на нефтебазе
     * (альтернатива А3). Пересечение рейсов машины и водителя проверяет триггер trg_trip_check (FR-16).
     */
    @Transactional
    public void approve(CurrentUser user, int id) {
        audit.setUser(user.id());
        requireStatus(trip(id), "draft");
        List<String> problems = new ArrayList<>(trips.findUnavailableTruck(id));
        problems.addAll(trips.findUnplannableRequests(id));
        problems.addAll(trips.findTankOverflows(id));
        problems.addAll(trips.findDepotShortages(id));
        if (!problems.isEmpty()) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_ENTITY,
                    "План устарел и не может быть утверждён", problems.stream().distinct().toList());
        }
        trips.approveTrip(id);
    }

    /** Отмена рейса до начала исполнения: поставки отменяются, заявки снова ожидают планирования. */
    @Transactional
    public void cancel(CurrentUser user, int id) {
        audit.setUser(user.id());
        requireStatus(trip(id), "draft", "approved");
        List<Integer> requestIds = deliveries.findRequestIdsByTrip(id);
        trips.setStatus(id, "cancelled");
        deliveries.cancelByTrip(id);
        for (Integer requestId : requestIds) {
            requests.returnToSubmittedIfUnplanned(requestId);
        }
    }

    // ---------- UC-02: загрузка на нефтебазе ----------

    @Transactional
    public void startLoading(CurrentUser user, int id) {
        audit.setUser(user.id());
        requireStatus(ownDepotTrip(user, id), "approved");
        requireNoOpenDeviations(id);
        trips.setStatus(id, "loading");
    }

    /** Регистрация фактически загруженного объёма отсека (FR-18). */
    @Transactional
    public void setActualVolume(CurrentUser user, int tripId, int loadId, BigDecimal volume) {
        audit.setUser(user.id());
        requireStatus(ownDepotTrip(user, tripId), "loading");
        if (volume == null || volume.signum() < 0) {
            throw new BusinessException("Укажите фактический объём (не меньше 0)");
        }
        if (loads.setActualVolume(tripId, loadId, volume) == 0) {
            throw BusinessException.notFound("Загрузка отсека");
        }
    }

    /**
     * Подтверждение завершения загрузки: сравнение факта с планом (FR-19) и проверка допустимости выезда
     * функцией check_trip_plan. При расхождении без решения диспетчера нужно зарегистрировать
     * отклонение (альтернатива А1).
     */
    @Transactional
    public void confirmLoading(CurrentUser user, int id) {
        audit.setUser(user.id());
        Trip trip = ownDepotTrip(user, id);
        requireStatus(trip, "loading");
        List<String> missing = loads.findWithoutActualVolume(id);
        if (!missing.isEmpty()) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_ENTITY, "Загрузка не завершена", missing);
        }
        requireNoOpenDeviations(id);
        List<String> mismatches = loads.findMismatches(id);
        boolean accepted = deviations.existsByTripIdAndTypeAndStatusIn(id, "loading_mismatch",
                List.of("decided", "closed"));
        if (!mismatches.isEmpty() && !accepted) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_ENTITY,
                    "Фактическая загрузка не совпадает с планом. Зарегистрируйте отклонение для решения диспетчера",
                    mismatches);
        }
        // время прибытия (BR-11) на этом шаге не проверяется: окна приёма проверены при утверждении
        List<String> violations = violations(id, code -> !code.equals("BR-11"));
        if (!violations.isEmpty()) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_ENTITY, "Выезд недопустим при такой загрузке",
                    violations);
        }
        // списание загруженного топлива с запаса нефтебазы
        Map<Integer, BigDecimal> loaded = new HashMap<>();
        for (CompartmentLoad load : loads.findByTripId(id)) {
            loaded.merge(load.getProductId(), load.getActualVolume(), BigDecimal::add);
        }
        loaded.forEach((productId, volume) -> {
            if (depots.takeStock(trip.getDepotId(), productId, volume) == 0) {
                throw new BusinessException("На нефтебазе недостаточно продукта для такой загрузки");
            }
        });
        trips.setStatus(id, "ready");
    }

    public List<String> loadingMismatches(int tripId) {
        return loads.findMismatches(tripId);
    }

    // ---------- UC-02: действия водителя ----------

    @Transactional
    public void depart(CurrentUser user, int id) {
        audit.setUser(user.id());
        requireStatus(ownDriverTrip(user, id), "ready");
        requireNoOpenDeviations(id);
        trips.markStarted(id);
        requests.markInProgressByTrip(id);
    }

    /**
     * Отметка прибытия на очередную АЗС (FR-21): остановки проходятся по порядку плана — на предыдущих
     * слив должен быть завершён, — а движение к АЗС допустимо по остаткам, массе и нагрузкам на оси.
     */
    @Transactional
    public void arrive(CurrentUser user, int stopId) {
        audit.setUser(user.id());
        TripStop stop = stops.findById(stopId).orElseThrow(() -> BusinessException.notFound("Остановка"));
        requireRunning(ownDriverTrip(user, stop.getTripId()));
        if (stop.getActualArrival() != null) {
            throw new BusinessException("Прибытие на эту АЗС уже отмечено");
        }
        List<String> unfinished = stops.findUnfinishedPreviousStops(stopId);
        if (!unfinished.isEmpty()) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_ENTITY,
                    "Это не очередная АЗС рейса: на предыдущих остановках слив не завершён", unfinished);
        }
        List<String> violations = violations(stop.getTripId(),
                code -> Set.of("BR-06", "BR-09", "BR-10").contains(code));
        if (!violations.isEmpty()) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_ENTITY,
                    "Дальнейшее движение недопустимо. Зарегистрируйте отклонение для решения диспетчера", violations);
        }
        stops.markArrival(stopId);
        deliveries.markArrived(stopId);
    }

    /**
     * Допуск к сливу (FR-22): оператор АЗС подтвердил резервуар и свободный объём,
     * процедура admit_discharge проверяет отклонения, BR-12, насос и допустимость дальнейшего движения.
     */
    @Transactional
    public void admit(CurrentUser user, int deliveryId) {
        audit.setUser(user.id());
        DeliveryContext d = delivery(deliveryId);
        if (!Objects.equals(d.stationId(), user.stationId())) {
            throw BusinessException.forbidden();
        }
        requireRunning(trip(d.tripId()));
        deliveries.admitDischarge(deliveryId);
    }

    /** Начало слива (FR-23); не более двух одновременных сливов проверяет триггер (BR-13). */
    @Transactional
    public void startDischarge(CurrentUser user, int deliveryId) {
        audit.setUser(user.id());
        DeliveryContext d = delivery(deliveryId);
        requireRunning(ownDriverTrip(user, d.tripId()));
        if (!"admitted".equals(d.delivery().getStatus())) {
            throw new BusinessException("Слив можно начать только после допуска");
        }
        deliveries.startDischarge(deliveryId);
    }

    /**
     * Завершение слива с фактическим объёмом (FR-24). Триггер пересчитывает остаток в отсеке (FR-25);
     * затем функция check_trip_plan проверяет допустимость дальнейшего движения — результат
     * возвращается водителю.
     */
    @Transactional
    public DischargeResultDto finishDischarge(CurrentUser user, int deliveryId, BigDecimal volume) {
        audit.setUser(user.id());
        DeliveryContext d = delivery(deliveryId);
        int tripId = d.tripId();
        requireRunning(ownDriverTrip(user, tripId));
        if (!"discharging".equals(d.delivery().getStatus())) {
            throw new BusinessException("Слив по этой поставке не начат");
        }
        if (volume == null || volume.signum() <= 0) {
            throw new BusinessException("Укажите отпущенный объём больше 0");
        }
        if (volume.compareTo(d.tank().getAvailableVolume()) > 0) {
            throw new BusinessException("Отпущенный объём больше доступного объёма резервуара (BR-12)");
        }
        deliveries.finishDischarge(deliveryId, volume);
        // остатки в отсеках, масса и нагрузки на оси после слива
        List<String> warnings = violations(tripId, code -> Set.of("BR-06", "BR-09", "BR-10").contains(code));
        return new DischargeResultDto(warnings.isEmpty(), warnings);
    }

    /**
     * Приёмка топлива оператором АЗС (FR-29): процедура accept_delivery фиксирует результат, оприходует
     * принятый объём и пересчитывает исполнение заявки (FR-30). Остаток резервуара увеличивается
     * на принятый объём — в той же транзакции (NFR-04).
     */
    @Transactional
    public void accept(CurrentUser user, int deliveryId, BigDecimal volume) {
        audit.setUser(user.id());
        DeliveryContext d = delivery(deliveryId);
        if (!Objects.equals(d.stationId(), user.stationId())) {
            throw BusinessException.forbidden();
        }
        if (volume == null) {
            throw new BusinessException("Укажите принятый объём");
        }
        if (deviations.existsByDeliveryIdAndStatus(deliveryId, "open")) {
            throw new BusinessException("По поставке есть отклонение без решения диспетчера");
        }
        deliveries.acceptDelivery(deliveryId, volume);
        if (volume.signum() > 0) {
            tanks.addAcceptedVolume(d.tank().getId(), volume);
        }
    }

    /** Завершение рейса диспетчером (FR-31): условия проверяет процедура complete_trip. */
    @Transactional
    public void complete(CurrentUser user, int id, String residualAction) {
        audit.setUser(user.id());
        trip(id);
        if (residualAction == null) {
            throw new BusinessException("Укажите решение по остатку топлива");
        }
        trips.completeTrip(id, residualAction);
    }

    // ---------- вспомогательное ----------

    public Trip trip(int id) {
        return trips.findById(id).orElseThrow(() -> BusinessException.notFound("Рейс"));
    }

    /** Поставка вместе с рейсом, АЗС и резервуаром. */
    private DeliveryContext delivery(int id) {
        Delivery delivery = deliveries.findById(id).orElseThrow(() -> BusinessException.notFound("Поставка"));
        TripStop stop = stops.findById(delivery.getStopId()).orElseThrow();
        RequestLine line = requestLines.findById(delivery.getRequestLineId()).orElseThrow();
        Tank tank = tanks.findById(line.getTankId()).orElseThrow();
        return new DeliveryContext(delivery, stop.getTripId(), stop.getStationId(), tank);
    }

    /** Рейс и АЗС поставки — для регистрации отклонения по поставке. */
    public int deliveryTripId(int deliveryId) {
        return delivery(deliveryId).tripId();
    }

    public int deliveryStationId(int deliveryId) {
        return delivery(deliveryId).stationId();
    }

    public long openDeviations(int tripId) {
        return deviations.countByTripIdAndStatus(tripId, "open");
    }

    /** Ожидание решения по отклонению блокирует дальнейший штатный переход рейса (UC-03, шаг 2). */
    private void requireNoOpenDeviations(int tripId) {
        if (openDeviations(tripId) > 0) {
            throw new BusinessException("По рейсу есть отклонение без решения диспетчера");
        }
    }

    /** Возобновление приостановленного рейса, когда по нему не осталось открытых отклонений. */
    public void resumeIfNoOpenDeviations(int tripId) {
        if (openDeviations(tripId) == 0) {
            trips.resumeIfSuspended(tripId);
        }
    }

    public void suspend(int tripId) {
        trips.setStatus(tripId, "suspended");
    }

    /** Связан ли пользователь с рейсом как участник (оператор нефтебазы, водитель, оператор АЗС). */
    public boolean isParticipant(CurrentUser user, Trip trip) {
        if (user.is(CurrentUser.DEPOT_OPERATOR)) {
            return trip.getDepotId().equals(user.depotId());
        }
        if (user.is(CurrentUser.DRIVER)) {
            return trip.getDriverId().equals(user.id());
        }
        if (user.is(CurrentUser.STATION_OPERATOR)) {
            return stops.existsByTripIdAndStationId(trip.getId(), user.stationId());
        }
        return false;
    }

    public void checkAccess(CurrentUser user, Trip trip) {
        if (user.is(CurrentUser.DISPATCHER) || user.is(CurrentUser.ADMIN)) {
            return;
        }
        if ("draft".equals(trip.getStatus()) || !isParticipant(user, trip)) {
            throw BusinessException.forbidden();
        }
    }

    /** Нарушения из check_trip_plan в виде «код: описание», отобранные по коду правила. */
    private List<String> violations(int tripId, Predicate<String> codeFilter) {
        return trips.checkTripPlan(tripId).stream()
                .filter(v -> codeFilter.test(v.ruleCode()))
                .map(v -> v.ruleCode() + ": " + v.details())
                .toList();
    }

    private Trip ownDepotTrip(CurrentUser user, int id) {
        Trip trip = trip(id);
        if (!trip.getDepotId().equals(user.depotId())) {
            throw BusinessException.forbidden();
        }
        return trip;
    }

    private Trip ownDriverTrip(CurrentUser user, int id) {
        Trip trip = trip(id);
        if (!trip.getDriverId().equals(user.id())) {
            throw BusinessException.forbidden();
        }
        return trip;
    }

    private static void requireRunning(Trip trip) {
        if ("suspended".equals(trip.getStatus())) {
            throw new BusinessException("Рейс приостановлен до решения диспетчера по отклонению");
        }
        requireStatus(trip, "in_progress");
    }

    private static void requireStatus(Trip trip, String... allowed) {
        if (!Arrays.asList(allowed).contains(trip.getStatus())) {
            throw new BusinessException("Операция недоступна: рейс в состоянии «" + trip.getStatus() + "»");
        }
    }
}
