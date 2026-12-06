package ru.itmo.fuel.service;

import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.itmo.fuel.repository.TripDao;
import ru.itmo.fuel.security.CurrentUser;

import java.math.BigDecimal;
import java.util.*;

/**
 * Рейсы: просмотр, утверждение (UC-01) и исполнение — загрузка, выезд, прибытие, допуск,
 * слив, приёмка, завершение (UC-02). Правила BR-xx проверяются триггерами и процедурами БД
 * (вызываются через {@link TripDao}); здесь — права участников и допустимость переходов состояний.
 */
@Service
@RequiredArgsConstructor
public class TripService {
    private final TripDao dao;
    private final AuditService audit;

    // ---------- просмотр ----------

    /** Рейсы, доступные пользователю: диспетчер — все, остальные — только связанные с ними. */
    public List<Map<String, Object>> list(CurrentUser user) {
        boolean all = user.is(CurrentUser.DISPATCHER) || user.is(CurrentUser.ADMIN);
        return dao.findTrips(all, user.depotId(), user.id(), user.stationId());
    }

    /** Карточка рейса: план загрузки, остановки и поставки, отклонения, проверка плана, история (FR-32). */
    public Map<String, Object> get(CurrentUser user, int id) {
        Map<String, Object> trip = trip(id);
        checkAccess(user, trip);
        Map<String, Object> result = new LinkedHashMap<>(dao.findTripDetails(id));
        result.put("loads", dao.findLoads(id));
        List<Map<String, Object>> stops = dao.findStops(id);
        for (Map<String, Object> stop : stops) {
            stop.put("deliveries", dao.findStopDeliveries(stop.get("id")));
        }
        result.put("stops", stops);
        result.put("deviations", dao.findDeviations(id));
        result.put("violations", dao.checkTripPlan(id));
        result.put("history", audit.history("trip", id));
        return result;
    }

    // ---------- UC-01: утверждение и отмена ----------

    /**
     * Утверждение плана (FR-15). Перед вызовом процедуры approve_trip повторно проверяется актуальность
     * данных: машина доступна, заявки не отменены, объёмы помещаются в резервуары (альтернатива А3).
     * Пересечение рейсов машины и водителя проверяет триггер trg_trip_check (FR-16).
     */
    @Transactional
    public void approve(CurrentUser user, int id) {
        audit.setUser(user.id());
        requireStatus(trip(id), "draft");
        List<String> problems = new ArrayList<>(dao.findUnavailableTruck(id));
        problems.addAll(dao.findUnplannableRequests(id));
        problems.addAll(dao.findTankOverflows(id));
        if (!problems.isEmpty()) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_ENTITY,
                    "План устарел и не может быть утверждён", problems.stream().distinct().toList());
        }
        dao.approveTrip(id);
    }

    /** Отмена рейса до начала исполнения; заявки снова ожидают планирования. */
    @Transactional
    public void cancel(CurrentUser user, int id) {
        audit.setUser(user.id());
        requireStatus(trip(id), "draft", "approved");
        dao.cancelTrip(id);
    }

    // ---------- UC-02: загрузка на нефтебазе ----------

    @Transactional
    public void startLoading(CurrentUser user, int id) {
        audit.setUser(user.id());
        requireStatus(ownDepotTrip(user, id), "approved");
        dao.setStatus(id, "loading");
    }

    /** Регистрация фактически загруженного объёма отсека (FR-18). */
    @Transactional
    public void setActualVolume(CurrentUser user, int tripId, int loadId, BigDecimal volume) {
        audit.setUser(user.id());
        requireStatus(ownDepotTrip(user, tripId), "loading");
        if (volume == null || volume.signum() < 0) {
            throw new BusinessException("Укажите фактический объём (не меньше 0)");
        }
        if (dao.setActualVolume(tripId, loadId, volume) == 0) {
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
        Map<String, Object> trip = ownDepotTrip(user, id);
        requireStatus(trip, "loading");
        List<String> missing = dao.findLoadsWithoutActualVolume(id);
        if (!missing.isEmpty()) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_ENTITY, "Загрузка не завершена", missing);
        }
        if (dao.countOpenDeviations(id) > 0) {
            throw new BusinessException("По рейсу есть отклонение без решения диспетчера");
        }
        List<String> mismatches = dao.findLoadingMismatches(id);
        if (!mismatches.isEmpty() && !dao.hasAcceptedLoadingMismatch(id)) {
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
        for (Map<String, Object> row : dao.sumLoadedByProduct(id)) {
            if (!dao.takeFromDepot(trip.get("depot_id"), row.get("product_id"), row.get("volume"))) {
                throw new BusinessException("На нефтебазе недостаточно продукта для такой загрузки");
            }
        }
        dao.setStatus(id, "ready");
    }

    public List<String> loadingMismatches(int tripId) {
        return dao.findLoadingMismatches(tripId);
    }

    // ---------- UC-02: действия водителя ----------

    @Transactional
    public void depart(CurrentUser user, int id) {
        audit.setUser(user.id());
        requireStatus(ownDriverTrip(user, id), "ready");
        dao.startTrip(id);
    }

    /** Отметка прибытия на АЗС (FR-21). */
    @Transactional
    public void arrive(CurrentUser user, int stopId) {
        audit.setUser(user.id());
        Map<String, Object> stop = dao.findStop(stopId).orElseThrow(() -> BusinessException.notFound("Остановка"));
        requireRunning(ownDriverTrip(user, (Integer) stop.get("trip_id")));
        if (stop.get("actual_arrival") != null) {
            throw new BusinessException("Прибытие на эту АЗС уже отмечено");
        }
        dao.markArrival(stopId);
    }

    /**
     * Допуск к сливу (FR-22): оператор АЗС подтвердил резервуар и свободный объём,
     * процедура admit_discharge проверяет отклонения, BR-12, насос и допустимость дальнейшего движения.
     */
    @Transactional
    public void admit(CurrentUser user, int deliveryId) {
        audit.setUser(user.id());
        Map<String, Object> d = delivery(deliveryId);
        if (!d.get("station_id").equals(user.stationId())) {
            throw BusinessException.forbidden();
        }
        requireRunning(trip((Integer) d.get("trip_id")));
        dao.admitDischarge(deliveryId);
    }

    /** Начало слива (FR-23); не более двух одновременных сливов проверяет триггер (BR-13). */
    @Transactional
    public void startDischarge(CurrentUser user, int deliveryId) {
        audit.setUser(user.id());
        Map<String, Object> d = delivery(deliveryId);
        requireRunning(ownDriverTrip(user, (Integer) d.get("trip_id")));
        if (!"admitted".equals(d.get("status"))) {
            throw new BusinessException("Слив можно начать только после допуска");
        }
        dao.startDischarge(deliveryId);
    }

    /**
     * Завершение слива с фактическим объёмом (FR-24). Триггер пересчитывает остаток в отсеке (FR-25);
     * затем функция check_trip_plan проверяет допустимость дальнейшего движения — результат
     * возвращается водителю.
     */
    @Transactional
    public Map<String, Object> finishDischarge(CurrentUser user, int deliveryId, BigDecimal volume) {
        audit.setUser(user.id());
        Map<String, Object> d = delivery(deliveryId);
        int tripId = (Integer) d.get("trip_id");
        requireRunning(ownDriverTrip(user, tripId));
        if (!"discharging".equals(d.get("status"))) {
            throw new BusinessException("Слив по этой поставке не начат");
        }
        if (volume == null || volume.signum() <= 0) {
            throw new BusinessException("Укажите отпущенный объём больше 0");
        }
        if (volume.compareTo((BigDecimal) d.get("tank_available")) > 0) {
            throw new BusinessException("Отпущенный объём больше доступного объёма резервуара (BR-12)");
        }
        dao.finishDischarge(deliveryId, volume);
        // остатки в отсеках, масса и нагрузки на оси после слива
        List<String> warnings = violations(tripId, code -> Set.of("BR-06", "BR-09", "BR-10").contains(code));
        return Map.of("movement_allowed", warnings.isEmpty(), "warnings", warnings);
    }

    /**
     * Приёмка топлива оператором АЗС (FR-29): процедура accept_delivery фиксирует результат, оприходует
     * принятый объём и пересчитывает исполнение заявки (FR-30). Остаток резервуара увеличивается
     * на принятый объём — в той же транзакции (NFR-04).
     */
    @Transactional
    public void accept(CurrentUser user, int deliveryId, BigDecimal volume) {
        audit.setUser(user.id());
        Map<String, Object> d = delivery(deliveryId);
        if (!d.get("station_id").equals(user.stationId())) {
            throw BusinessException.forbidden();
        }
        if (volume == null) {
            throw new BusinessException("Укажите принятый объём");
        }
        dao.acceptDelivery(deliveryId, volume);
        if (volume.signum() > 0) {
            dao.addToTank(d.get("tank_id"), volume);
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
        dao.completeTrip(id, residualAction);
    }

    // ---------- вспомогательное ----------

    public Map<String, Object> trip(int id) {
        return dao.findTrip(id).orElseThrow(() -> BusinessException.notFound("Рейс"));
    }

    /** Поставка вместе с рейсом, АЗС и резервуаром. */
    public Map<String, Object> delivery(int id) {
        return dao.findDelivery(id).orElseThrow(() -> BusinessException.notFound("Поставка"));
    }

    public int openDeviations(int tripId) {
        return dao.countOpenDeviations(tripId);
    }

    /** Возобновление приостановленного рейса, когда по нему не осталось открытых отклонений. */
    public void resumeIfNoOpenDeviations(int tripId) {
        if (dao.countOpenDeviations(tripId) == 0) {
            dao.resumeIfSuspended(tripId);
        }
    }

    public void suspend(int tripId) {
        dao.setStatus(tripId, "suspended");
    }

    /** Связан ли пользователь с рейсом как участник (оператор нефтебазы, водитель, оператор АЗС). */
    public boolean isParticipant(CurrentUser user, Map<String, Object> trip) {
        if (user.is(CurrentUser.DEPOT_OPERATOR)) {
            return trip.get("depot_id").equals(user.depotId());
        }
        if (user.is(CurrentUser.DRIVER)) {
            return trip.get("driver_id").equals(user.id());
        }
        if (user.is(CurrentUser.STATION_OPERATOR)) {
            return dao.stopsAtStation(trip.get("id"), user.stationId());
        }
        return false;
    }

    public void checkAccess(CurrentUser user, Map<String, Object> trip) {
        if (user.is(CurrentUser.DISPATCHER) || user.is(CurrentUser.ADMIN)) {
            return;
        }
        if (!isParticipant(user, trip)) {
            throw BusinessException.forbidden();
        }
    }

    /** Нарушения из check_trip_plan в виде «код: описание», отобранные по коду правила. */
    private List<String> violations(int tripId, java.util.function.Predicate<String> codeFilter) {
        return dao.checkTripPlan(tripId).stream()
                .filter(v -> codeFilter.test((String) v.get("rule_code")))
                .map(v -> v.get("rule_code") + ": " + v.get("details"))
                .toList();
    }

    private Map<String, Object> ownDepotTrip(CurrentUser user, int id) {
        Map<String, Object> trip = trip(id);
        if (!trip.get("depot_id").equals(user.depotId())) {
            throw BusinessException.forbidden();
        }
        return trip;
    }

    private Map<String, Object> ownDriverTrip(CurrentUser user, int id) {
        Map<String, Object> trip = trip(id);
        if (!trip.get("driver_id").equals(user.id())) {
            throw BusinessException.forbidden();
        }
        return trip;
    }

    private static void requireRunning(Map<String, Object> trip) {
        if ("suspended".equals(trip.get("status"))) {
            throw new BusinessException("Рейс приостановлен до решения диспетчера по отклонению");
        }
        requireStatus(trip, "in_progress");
    }

    private static void requireStatus(Map<String, Object> trip, String... allowed) {
        if (!Arrays.asList(allowed).contains((String) trip.get("status"))) {
            throw new BusinessException("Операция недоступна: рейс в состоянии «" + trip.get("status") + "»");
        }
    }
}
