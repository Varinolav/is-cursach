package ru.itmo.fuel.service;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.itmo.fuel.security.CurrentUser;

import java.math.BigDecimal;
import java.util.*;

/**
 * Рейсы: просмотр, утверждение (UC-01) и исполнение — загрузка, выезд, прибытие, допуск,
 * слив, приёмка, завершение (UC-02). Правила BR-xx проверяются триггерами и процедурами БД;
 * здесь — права участников и допустимость переходов состояний.
 */
@Service
@RequiredArgsConstructor
public class TripService {
    private final JdbcTemplate jdbc;
    private final AuditService audit;

    // ---------- просмотр ----------

    /** Рейсы, доступные пользователю: диспетчер — все, остальные — только связанные с ними. */
    public List<Map<String, Object>> list(CurrentUser user) {
        return jdbc.queryForList("""
                SELECT t.id, t.status, t.planned_start, t.planned_end, t.actual_start, t.actual_end,
                       t.residual_action, tk.reg_number, u.full_name AS driver_name, d.name AS depot_name,
                       (SELECT string_agg(s.name, ' → ' ORDER BY ts.seq_no) FROM trip_stop ts
                        JOIN station s ON s.id = ts.station_id WHERE ts.trip_id = t.id) AS route,
                       (SELECT count(*) FROM deviation dv WHERE dv.trip_id = t.id AND dv.status <> 'closed')
                           AS open_deviations
                FROM trip t JOIN truck tk ON tk.id = t.truck_id JOIN app_user u ON u.id = t.driver_id
                JOIN depot d ON d.id = t.depot_id
                WHERE ? OR (?::int IS NOT NULL AND t.depot_id = ?::int) OR t.driver_id = ?
                   OR (?::int IS NOT NULL AND EXISTS (SELECT 1 FROM trip_stop ts
                                                      WHERE ts.trip_id = t.id AND ts.station_id = ?::int))
                ORDER BY t.planned_start DESC, t.id DESC""",
                user.is(CurrentUser.DISPATCHER) || user.is(CurrentUser.ADMIN),
                user.depotId(), user.depotId(), user.id(), user.stationId(), user.stationId());
    }

    /** Карточка рейса: план загрузки, остановки и поставки, отклонения, проверка плана, история (FR-32). */
    public Map<String, Object> get(CurrentUser user, int id) {
        Map<String, Object> trip = trip(id);
        checkAccess(user, trip);
        Map<String, Object> result = new LinkedHashMap<>(jdbc.queryForMap("""
                SELECT t.*, tk.reg_number, p.has_pump, p.has_meter, p.curb_mass, p.max_gross_mass,
                       u.full_name AS driver_name, d.name AS depot_name
                FROM trip t JOIN truck tk ON tk.id = t.truck_id JOIN truck_parameters p ON p.truck_id = tk.id
                JOIN app_user u ON u.id = t.driver_id JOIN depot d ON d.id = t.depot_id
                WHERE t.id = ?""", id));
        result.put("loads", jdbc.queryForList("""
                SELECT l.*, c.number AS compartment_number, c.capacity, p.name AS product_name
                FROM compartment_load l JOIN compartment c ON c.id = l.compartment_id
                JOIN product p ON p.id = l.product_id
                WHERE l.trip_id = ? ORDER BY c.number""", id));
        List<Map<String, Object>> stops = jdbc.queryForList("""
                SELECT ts.*, s.name AS station_name, s.address
                FROM trip_stop ts JOIN station s ON s.id = ts.station_id
                WHERE ts.trip_id = ? ORDER BY ts.seq_no""", id);
        for (Map<String, Object> stop : stops) {
            stop.put("deliveries", jdbc.queryForList("""
                    SELECT d.*, c.number AS compartment_number, p.name AS product_name, t.number AS tank_number,
                           t.id AS tank_id, t.available_volume AS tank_available, t.current_volume AS tank_current,
                           t.capacity AS tank_capacity, rl.request_id, rl.needs_pump, l.discharge_mode
                    FROM delivery d JOIN compartment_load l ON l.id = d.compartment_load_id
                    JOIN compartment c ON c.id = l.compartment_id JOIN product p ON p.id = l.product_id
                    JOIN request_line rl ON rl.id = d.request_line_id JOIN tank t ON t.id = rl.tank_id
                    WHERE d.stop_id = ? ORDER BY d.id""", stop.get("id")));
        }
        result.put("stops", stops);
        result.put("deviations", jdbc.queryForList(
                "SELECT * FROM deviation WHERE trip_id = ? ORDER BY id", id));
        result.put("violations", jdbc.queryForList("SELECT * FROM check_trip_plan(?)", id));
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
        Map<String, Object> trip = trip(id);
        requireStatus(trip, "draft");
        List<String> problems = new ArrayList<>(jdbc.queryForList("""
                SELECT 'Бензовоз ' || tk.reg_number || ' недоступен' FROM trip t JOIN truck tk ON tk.id = t.truck_id
                WHERE t.id = ? AND NOT tk.is_available""", String.class, id));
        problems.addAll(jdbc.queryForList("""
                SELECT 'Заявка ' || r.id || ' в статусе ' || r.status || ' и не может быть запланирована'
                FROM delivery d JOIN trip_stop s ON s.id = d.stop_id
                JOIN request_line rl ON rl.id = d.request_line_id JOIN fuel_request r ON r.id = rl.request_id
                WHERE s.trip_id = ? AND r.status NOT IN ('submitted', 'partially_done', 'planned')""",
                String.class, id));
        problems.addAll(jdbc.queryForList("""
                SELECT 'Резервуар ' || t.number || ' (' || st.name || '): доступно ' || t.available_volume
                       || ' л, запланировано ' || d.planned_volume || ' л (BR-12)'
                FROM delivery d JOIN trip_stop s ON s.id = d.stop_id
                JOIN request_line rl ON rl.id = d.request_line_id JOIN tank t ON t.id = rl.tank_id
                JOIN station st ON st.id = t.station_id
                WHERE s.trip_id = ? AND d.planned_volume > t.available_volume""", String.class, id));
        if (!problems.isEmpty()) {
            throw new BusinessException(org.springframework.http.HttpStatus.UNPROCESSABLE_ENTITY,
                    "План устарел и не может быть утверждён", problems.stream().distinct().toList());
        }
        jdbc.update("CALL approve_trip(?)", id);
    }

    /** Отмена рейса до начала исполнения; заявки снова ожидают планирования. */
    @Transactional
    public void cancel(CurrentUser user, int id) {
        audit.setUser(user.id());
        Map<String, Object> trip = trip(id);
        requireStatus(trip, "draft", "approved");
        jdbc.update("UPDATE trip SET status = 'cancelled' WHERE id = ?", id);
        List<Integer> requestIds = jdbc.queryForList("""
                SELECT DISTINCT rl.request_id FROM delivery d JOIN trip_stop s ON s.id = d.stop_id
                JOIN request_line rl ON rl.id = d.request_line_id WHERE s.trip_id = ?""", Integer.class, id);
        jdbc.update("""
                UPDATE delivery SET status = 'cancelled'
                WHERE stop_id IN (SELECT id FROM trip_stop WHERE trip_id = ?)""", id);
        for (Integer requestId : requestIds) {
            jdbc.update("""
                    UPDATE fuel_request r SET status = 'submitted'
                    WHERE r.id = ? AND r.status = 'planned'
                      AND NOT EXISTS (SELECT 1 FROM delivery d JOIN request_line rl ON rl.id = d.request_line_id
                                      WHERE rl.request_id = r.id AND d.status <> 'cancelled')""", requestId);
        }
    }

    // ---------- UC-02: загрузка на нефтебазе ----------

    @Transactional
    public void startLoading(CurrentUser user, int id) {
        audit.setUser(user.id());
        Map<String, Object> trip = ownDepotTrip(user, id);
        requireStatus(trip, "approved");
        jdbc.update("UPDATE trip SET status = 'loading' WHERE id = ?", id);
    }

    /** Регистрация фактически загруженного объёма отсека (FR-18). */
    @Transactional
    public void setActualVolume(CurrentUser user, int tripId, int loadId, BigDecimal volume) {
        audit.setUser(user.id());
        Map<String, Object> trip = ownDepotTrip(user, tripId);
        requireStatus(trip, "loading");
        if (volume == null || volume.signum() < 0) {
            throw new BusinessException("Укажите фактический объём (не меньше 0)");
        }
        int updated = jdbc.update("UPDATE compartment_load SET actual_volume = ? WHERE id = ? AND trip_id = ?",
                volume, loadId, tripId);
        if (updated == 0) {
            throw BusinessException.notFound("Загрузка отсека");
        }
    }

    /**
     * Подтверждение завершения загрузки: сравнение факта с планом (FR-19) и проверка допустимости выезда.
     * При расхождении без решения диспетчера нужно зарегистрировать отклонение (альтернатива А1).
     */
    @Transactional
    public void confirmLoading(CurrentUser user, int id) {
        audit.setUser(user.id());
        Map<String, Object> trip = ownDepotTrip(user, id);
        requireStatus(trip, "loading");
        List<String> problems = new ArrayList<>(jdbc.queryForList("""
                SELECT 'Отсек ' || c.number || ': не указан фактический объём'
                FROM compartment_load l JOIN compartment c ON c.id = l.compartment_id
                WHERE l.trip_id = ? AND l.actual_volume IS NULL""", String.class, id));
        if (!problems.isEmpty()) {
            throw new BusinessException(org.springframework.http.HttpStatus.UNPROCESSABLE_ENTITY,
                    "Загрузка не завершена", problems);
        }
        if (openDeviations(id) > 0) {
            throw new BusinessException("По рейсу есть отклонение без решения диспетчера");
        }
        List<String> mismatches = loadingMismatches(id);
        boolean accepted = Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS (SELECT 1 FROM deviation WHERE trip_id = ? AND type = 'loading_mismatch'
                               AND status IN ('decided', 'closed'))""", Boolean.class, id));
        if (!mismatches.isEmpty() && !accepted) {
            throw new BusinessException(org.springframework.http.HttpStatus.UNPROCESSABLE_ENTITY,
                    "Фактическая загрузка не совпадает с планом. Зарегистрируйте отклонение для решения диспетчера",
                    mismatches);
        }
        List<String> violations = jdbc.queryForList("""
                SELECT rule_code || ': ' || details FROM check_trip_plan(?) WHERE rule_code <> 'BR-11'""",
                String.class, id);
        if (!violations.isEmpty()) {
            throw new BusinessException(org.springframework.http.HttpStatus.UNPROCESSABLE_ENTITY,
                    "Выезд недопустим при такой загрузке", violations);
        }
        // списание загруженного топлива с запаса нефтебазы
        List<Map<String, Object>> loaded = jdbc.queryForList("""
                SELECT product_id, sum(actual_volume) AS volume FROM compartment_load
                WHERE trip_id = ? GROUP BY product_id""", id);
        for (Map<String, Object> row : loaded) {
            int updated = jdbc.update("""
                    UPDATE depot_product SET available_volume = available_volume - ?
                    WHERE depot_id = ? AND product_id = ? AND available_volume >= ?""",
                    row.get("volume"), trip.get("depot_id"), row.get("product_id"), row.get("volume"));
            if (updated == 0) {
                throw new BusinessException("На нефтебазе недостаточно продукта для такой загрузки");
            }
        }
        jdbc.update("UPDATE trip SET status = 'ready' WHERE id = ?", id);
    }

    public List<String> loadingMismatches(int tripId) {
        return jdbc.queryForList("""
                SELECT 'Отсек ' || c.number || ': план ' || l.planned_volume || ' л, факт ' || l.actual_volume || ' л'
                FROM compartment_load l JOIN compartment c ON c.id = l.compartment_id
                WHERE l.trip_id = ? AND l.actual_volume IS NOT NULL AND l.actual_volume <> l.planned_volume
                ORDER BY c.number""", String.class, tripId);
    }

    // ---------- UC-02: действия водителя ----------

    @Transactional
    public void depart(CurrentUser user, int id) {
        audit.setUser(user.id());
        Map<String, Object> trip = ownDriverTrip(user, id);
        requireStatus(trip, "ready");
        jdbc.update("UPDATE trip SET status = 'in_progress', actual_start = now() WHERE id = ?", id);
        jdbc.update("""
                UPDATE fuel_request SET status = 'in_progress'
                WHERE status = 'planned' AND id IN (
                    SELECT rl.request_id FROM delivery d JOIN trip_stop s ON s.id = d.stop_id
                    JOIN request_line rl ON rl.id = d.request_line_id
                    WHERE s.trip_id = ? AND d.status <> 'cancelled')""", id);
    }

    /** Отметка прибытия на АЗС (FR-21). */
    @Transactional
    public void arrive(CurrentUser user, int stopId) {
        audit.setUser(user.id());
        Map<String, Object> stop = queryOne("SELECT * FROM trip_stop WHERE id = ?", "Остановка", stopId);
        int tripId = (Integer) stop.get("trip_id");
        Map<String, Object> trip = ownDriverTrip(user, tripId);
        requireRunning(trip);
        if (stop.get("actual_arrival") != null) {
            throw new BusinessException("Прибытие на эту АЗС уже отмечено");
        }
        jdbc.update("UPDATE trip_stop SET actual_arrival = now() WHERE id = ?", stopId);
        jdbc.update("UPDATE delivery SET status = 'arrived' WHERE stop_id = ? AND status = 'planned'", stopId);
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
        jdbc.update("CALL admit_discharge(?)", deliveryId);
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
        jdbc.update("UPDATE delivery SET status = 'discharging', started_at = now() WHERE id = ?", deliveryId);
    }

    /**
     * Завершение слива с фактическим объёмом (FR-24). Триггер пересчитывает остаток в отсеке (FR-25);
     * затем проверяется допустимость дальнейшего движения — результат возвращается водителю.
     */
    @Transactional
    public Map<String, Object> finishDischarge(CurrentUser user, int deliveryId, BigDecimal volume) {
        audit.setUser(user.id());
        Map<String, Object> d = delivery(deliveryId);
        requireRunning(ownDriverTrip(user, (Integer) d.get("trip_id")));
        if (!"discharging".equals(d.get("status"))) {
            throw new BusinessException("Слив по этой поставке не начат");
        }
        if (volume == null || volume.signum() <= 0) {
            throw new BusinessException("Укажите отпущенный объём больше 0");
        }
        if (volume.compareTo((BigDecimal) d.get("tank_available")) > 0) {
            throw new BusinessException("Отпущенный объём больше доступного объёма резервуара (BR-12)");
        }
        jdbc.update("""
                UPDATE delivery SET status = 'measured', dispensed_volume = ?, finished_at = now()
                WHERE id = ?""", volume, deliveryId);
        List<String> warnings = jdbc.queryForList("""
                SELECT rule_code || ': ' || details FROM check_trip_plan(?)
                WHERE rule_code IN ('BR-06', 'BR-09', 'BR-10')""", String.class, d.get("trip_id"));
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
        jdbc.update("CALL accept_delivery(?, ?)", deliveryId, volume);
        if (volume.signum() > 0) {
            jdbc.update("""
                    UPDATE tank SET current_volume = least(current_volume + ?, capacity),
                                    available_volume = greatest(available_volume - ?, 0),
                                    measured_at = now()
                    WHERE id = ?""", volume, volume, d.get("tank_id"));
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
        jdbc.update("CALL complete_trip(?, ?::residual_action)", id, residualAction);
    }

    // ---------- вспомогательное ----------

    public Map<String, Object> trip(int id) {
        return queryOne("SELECT *, status::text AS status FROM trip WHERE id = ?", "Рейс", id);
    }

    /** Поставка вместе с рейсом, АЗС и резервуаром. */
    public Map<String, Object> delivery(int id) {
        return queryOne("""
                SELECT d.*, d.status::text AS status, s.trip_id, s.station_id, rl.tank_id,
                       t.available_volume AS tank_available
                FROM delivery d JOIN trip_stop s ON s.id = d.stop_id
                JOIN request_line rl ON rl.id = d.request_line_id JOIN tank t ON t.id = rl.tank_id
                WHERE d.id = ?""", "Поставка", id);
    }

    public int openDeviations(int tripId) {
        Integer n = jdbc.queryForObject("SELECT count(*) FROM deviation WHERE trip_id = ? AND status = 'open'",
                Integer.class, tripId);
        return n == null ? 0 : n;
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
            return Boolean.TRUE.equals(jdbc.queryForObject(
                    "SELECT EXISTS (SELECT 1 FROM trip_stop WHERE trip_id = ? AND station_id = ?)",
                    Boolean.class, trip.get("id"), user.stationId()));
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

    private Map<String, Object> queryOne(String sql, String what, Object id) {
        List<Map<String, Object>> rows = jdbc.queryForList(sql, id);
        if (rows.isEmpty()) {
            throw BusinessException.notFound(what);
        }
        return rows.get(0);
    }
}
