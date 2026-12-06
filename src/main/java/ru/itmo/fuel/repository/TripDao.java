package ru.itmo.fuel.repository;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Уровень хранения рейсов: запросы к trip, trip_stop, compartment_load, delivery
 * и вызовы функций/процедур этапа 2 — check_trip_plan, approve_trip, admit_discharge,
 * accept_delivery, complete_trip.
 */
@Repository
@RequiredArgsConstructor
public class TripDao {
    private final JdbcTemplate jdbc;

    // ---------- функции и процедуры PL/pgSQL ----------

    /** Нарушения плана рейса: функция check_trip_plan (строки rule_code, details). */
    public List<Map<String, Object>> checkTripPlan(int tripId) {
        return jdbc.queryForList("SELECT * FROM check_trip_plan(?)", tripId);
    }

    public void approveTrip(int tripId) {
        jdbc.update("CALL approve_trip(?)", tripId);
    }

    public void admitDischarge(int deliveryId) {
        jdbc.update("CALL admit_discharge(?)", deliveryId);
    }

    public void acceptDelivery(int deliveryId, BigDecimal volume) {
        jdbc.update("CALL accept_delivery(?, ?)", deliveryId, volume);
    }

    public void completeTrip(int tripId, String residualAction) {
        jdbc.update("CALL complete_trip(?, ?::residual_action)", tripId, residualAction);
    }

    // ---------- чтение ----------

    /** Рейсы: все (allTrips) или связанные с нефтебазой, водителем или АЗС пользователя. */
    public List<Map<String, Object>> findTrips(boolean allTrips, Integer depotId, int driverId, Integer stationId) {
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
                allTrips, depotId, depotId, driverId, stationId, stationId);
    }

    public Optional<Map<String, Object>> findTrip(int id) {
        return one("SELECT *, status::text AS status FROM trip WHERE id = ?", id);
    }

    /** Рейс с машиной, водителем и нефтебазой — для карточки. */
    public Map<String, Object> findTripDetails(int id) {
        return jdbc.queryForMap("""
                SELECT t.*, tk.reg_number, p.has_pump, p.has_meter, p.curb_mass, p.max_gross_mass,
                       u.full_name AS driver_name, d.name AS depot_name
                FROM trip t JOIN truck tk ON tk.id = t.truck_id JOIN truck_parameters p ON p.truck_id = tk.id
                JOIN app_user u ON u.id = t.driver_id JOIN depot d ON d.id = t.depot_id
                WHERE t.id = ?""", id);
    }

    public List<Map<String, Object>> findLoads(int tripId) {
        return jdbc.queryForList("""
                SELECT l.*, c.number AS compartment_number, c.capacity, p.name AS product_name
                FROM compartment_load l JOIN compartment c ON c.id = l.compartment_id
                JOIN product p ON p.id = l.product_id
                WHERE l.trip_id = ? ORDER BY c.number""", tripId);
    }

    public List<Map<String, Object>> findStops(int tripId) {
        return jdbc.queryForList("""
                SELECT ts.*, s.name AS station_name, s.address
                FROM trip_stop ts JOIN station s ON s.id = ts.station_id
                WHERE ts.trip_id = ? ORDER BY ts.seq_no""", tripId);
    }

    public Optional<Map<String, Object>> findStop(int stopId) {
        return one("SELECT * FROM trip_stop WHERE id = ?", stopId);
    }

    public List<Map<String, Object>> findStopDeliveries(Object stopId) {
        return jdbc.queryForList("""
                SELECT d.*, c.number AS compartment_number, p.name AS product_name, t.number AS tank_number,
                       t.id AS tank_id, t.available_volume AS tank_available, t.current_volume AS tank_current,
                       t.capacity AS tank_capacity, rl.request_id, rl.needs_pump, l.discharge_mode
                FROM delivery d JOIN compartment_load l ON l.id = d.compartment_load_id
                JOIN compartment c ON c.id = l.compartment_id JOIN product p ON p.id = l.product_id
                JOIN request_line rl ON rl.id = d.request_line_id JOIN tank t ON t.id = rl.tank_id
                WHERE d.stop_id = ? ORDER BY d.id""", stopId);
    }

    /** Поставка вместе с рейсом, АЗС и резервуаром. */
    public Optional<Map<String, Object>> findDelivery(int id) {
        return one("""
                SELECT d.*, d.status::text AS status, s.trip_id, s.station_id, rl.tank_id,
                       t.available_volume AS tank_available
                FROM delivery d JOIN trip_stop s ON s.id = d.stop_id
                JOIN request_line rl ON rl.id = d.request_line_id JOIN tank t ON t.id = rl.tank_id
                WHERE d.id = ?""", id);
    }

    public List<Map<String, Object>> findDeviations(int tripId) {
        return jdbc.queryForList("SELECT * FROM deviation WHERE trip_id = ? ORDER BY id", tripId);
    }

    public int countOpenDeviations(int tripId) {
        Integer n = jdbc.queryForObject("SELECT count(*) FROM deviation WHERE trip_id = ? AND status = 'open'",
                Integer.class, tripId);
        return n == null ? 0 : n;
    }

    public boolean hasAcceptedLoadingMismatch(int tripId) {
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS (SELECT 1 FROM deviation WHERE trip_id = ? AND type = 'loading_mismatch'
                               AND status IN ('decided', 'closed'))""", Boolean.class, tripId));
    }

    public boolean stopsAtStation(Object tripId, Integer stationId) {
        return Boolean.TRUE.equals(jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM trip_stop WHERE trip_id = ? AND station_id = ?)",
                Boolean.class, tripId, stationId));
    }

    // ---------- актуальность плана перед утверждением ----------

    public List<String> findUnavailableTruck(int tripId) {
        return jdbc.queryForList("""
                SELECT 'Бензовоз ' || tk.reg_number || ' недоступен' FROM trip t JOIN truck tk ON tk.id = t.truck_id
                WHERE t.id = ? AND NOT tk.is_available""", String.class, tripId);
    }

    public List<String> findUnplannableRequests(int tripId) {
        return jdbc.queryForList("""
                SELECT 'Заявка ' || r.id || ' в статусе ' || r.status || ' и не может быть запланирована'
                FROM delivery d JOIN trip_stop s ON s.id = d.stop_id
                JOIN request_line rl ON rl.id = d.request_line_id JOIN fuel_request r ON r.id = rl.request_id
                WHERE s.trip_id = ? AND r.status NOT IN ('submitted', 'partially_done', 'planned')""",
                String.class, tripId);
    }

    public List<String> findTankOverflows(int tripId) {
        return jdbc.queryForList("""
                SELECT 'Резервуар ' || t.number || ' (' || st.name || '): доступно ' || t.available_volume
                       || ' л, запланировано ' || d.planned_volume || ' л (BR-12)'
                FROM delivery d JOIN trip_stop s ON s.id = d.stop_id
                JOIN request_line rl ON rl.id = d.request_line_id JOIN tank t ON t.id = rl.tank_id
                JOIN station st ON st.id = t.station_id
                WHERE s.trip_id = ? AND d.planned_volume > t.available_volume""", String.class, tripId);
    }

    // ---------- загрузка ----------

    public List<String> findLoadsWithoutActualVolume(int tripId) {
        return jdbc.queryForList("""
                SELECT 'Отсек ' || c.number || ': не указан фактический объём'
                FROM compartment_load l JOIN compartment c ON c.id = l.compartment_id
                WHERE l.trip_id = ? AND l.actual_volume IS NULL""", String.class, tripId);
    }

    public List<String> findLoadingMismatches(int tripId) {
        return jdbc.queryForList("""
                SELECT 'Отсек ' || c.number || ': план ' || l.planned_volume || ' л, факт ' || l.actual_volume || ' л'
                FROM compartment_load l JOIN compartment c ON c.id = l.compartment_id
                WHERE l.trip_id = ? AND l.actual_volume IS NOT NULL AND l.actual_volume <> l.planned_volume
                ORDER BY c.number""", String.class, tripId);
    }

    public int setActualVolume(int tripId, int loadId, BigDecimal volume) {
        return jdbc.update("UPDATE compartment_load SET actual_volume = ? WHERE id = ? AND trip_id = ?",
                volume, loadId, tripId);
    }

    /** Фактически загруженный объём по продуктам: строки product_id, volume. */
    public List<Map<String, Object>> sumLoadedByProduct(int tripId) {
        return jdbc.queryForList("""
                SELECT product_id, sum(actual_volume) AS volume FROM compartment_load
                WHERE trip_id = ? GROUP BY product_id""", tripId);
    }

    /** Списание с запаса нефтебазы; false — запаса не хватает. */
    public boolean takeFromDepot(Object depotId, Object productId, Object volume) {
        return jdbc.update("""
                UPDATE depot_product SET available_volume = available_volume - ?
                WHERE depot_id = ? AND product_id = ? AND available_volume >= ?""",
                volume, depotId, productId, volume) > 0;
    }

    // ---------- изменения состояния ----------

    public void setStatus(int tripId, String status) {
        jdbc.update("UPDATE trip SET status = ?::trip_status WHERE id = ?", status, tripId);
    }

    public void resumeIfSuspended(int tripId) {
        jdbc.update("UPDATE trip SET status = 'in_progress' WHERE id = ? AND status = 'suspended'", tripId);
    }

    public void startTrip(int tripId) {
        jdbc.update("UPDATE trip SET status = 'in_progress', actual_start = now() WHERE id = ?", tripId);
        jdbc.update("""
                UPDATE fuel_request SET status = 'in_progress'
                WHERE status = 'planned' AND id IN (
                    SELECT rl.request_id FROM delivery d JOIN trip_stop s ON s.id = d.stop_id
                    JOIN request_line rl ON rl.id = d.request_line_id
                    WHERE s.trip_id = ? AND d.status <> 'cancelled')""", tripId);
    }

    /** Отмена рейса: поставки отменяются, заявки без других поставок снова ждут планирования. */
    public void cancelTrip(int tripId) {
        jdbc.update("UPDATE trip SET status = 'cancelled' WHERE id = ?", tripId);
        List<Integer> requestIds = jdbc.queryForList("""
                SELECT DISTINCT rl.request_id FROM delivery d JOIN trip_stop s ON s.id = d.stop_id
                JOIN request_line rl ON rl.id = d.request_line_id WHERE s.trip_id = ?""", Integer.class, tripId);
        jdbc.update("""
                UPDATE delivery SET status = 'cancelled'
                WHERE stop_id IN (SELECT id FROM trip_stop WHERE trip_id = ?)""", tripId);
        for (Integer requestId : requestIds) {
            jdbc.update("""
                    UPDATE fuel_request r SET status = 'submitted'
                    WHERE r.id = ? AND r.status = 'planned'
                      AND NOT EXISTS (SELECT 1 FROM delivery d JOIN request_line rl ON rl.id = d.request_line_id
                                      WHERE rl.request_id = r.id AND d.status <> 'cancelled')""", requestId);
        }
    }

    public void markArrival(int stopId) {
        jdbc.update("UPDATE trip_stop SET actual_arrival = now() WHERE id = ?", stopId);
        jdbc.update("UPDATE delivery SET status = 'arrived' WHERE stop_id = ? AND status = 'planned'", stopId);
    }

    public void startDischarge(int deliveryId) {
        jdbc.update("UPDATE delivery SET status = 'discharging', started_at = now() WHERE id = ?", deliveryId);
    }

    public void finishDischarge(int deliveryId, BigDecimal volume) {
        jdbc.update("""
                UPDATE delivery SET status = 'measured', dispensed_volume = ?, finished_at = now()
                WHERE id = ?""", volume, deliveryId);
    }

    /** Оприходование принятого объёма в резервуар АЗС. */
    public void addToTank(Object tankId, BigDecimal volume) {
        jdbc.update("""
                UPDATE tank SET current_volume = least(current_volume + ?, capacity),
                                available_volume = greatest(available_volume - ?, 0),
                                measured_at = now()
                WHERE id = ?""", volume, volume, tankId);
    }

    private Optional<Map<String, Object>> one(String sql, Object id) {
        List<Map<String, Object>> rows = jdbc.queryForList(sql, id);
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.get(0));
    }

}
