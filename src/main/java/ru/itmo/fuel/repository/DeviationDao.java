package ru.itmo.fuel.repository;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Уровень хранения отклонений: таблица deviation и процедура resolve_deviation этапа 2. */
@Repository
@RequiredArgsConstructor
public class DeviationDao {
    private final JdbcTemplate jdbc;

    /** Решение по отклонению: процедура resolve_deviation перестраивает оставшуюся часть плана. */
    public void resolveDeviation(int deviationId, String decision, BigDecimal volume) {
        jdbc.update("CALL resolve_deviation(?, ?::deviation_decision, ?)", deviationId, decision, volume);
    }

    public List<Map<String, Object>> findAll() {
        return jdbc.queryForList("""
                SELECT dv.*, t.status AS trip_status, t.depot_id, t.driver_id, tk.reg_number,
                       d.planned_volume AS delivery_planned, s.name AS station_name
                FROM deviation dv JOIN trip t ON t.id = dv.trip_id JOIN truck tk ON tk.id = t.truck_id
                LEFT JOIN delivery d ON d.id = dv.delivery_id
                LEFT JOIN trip_stop ts ON ts.id = d.stop_id LEFT JOIN station s ON s.id = ts.station_id
                ORDER BY dv.status = 'closed', dv.registered_at DESC""");
    }

    public Optional<Map<String, Object>> findById(int id) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT *, status::text AS status FROM deviation WHERE id = ?", id);
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.get(0));
    }

    /** Поставки рейса после применения решения — для предварительного просмотра. */
    public List<Map<String, Object>> findTripDeliveries(Object tripId) {
        return jdbc.queryForList("""
                SELECT d.id, d.status, d.planned_volume, s.seq_no, st.name AS station_name,
                       c.number AS compartment_number
                FROM delivery d JOIN trip_stop s ON s.id = d.stop_id JOIN station st ON st.id = s.station_id
                JOIN compartment_load l ON l.id = d.compartment_load_id
                JOIN compartment c ON c.id = l.compartment_id
                WHERE s.trip_id = ? ORDER BY s.seq_no, d.id""", tripId);
    }

    public int insert(Integer tripId, Integer deliveryId, String type, String description) {
        Integer id = jdbc.queryForObject("""
                INSERT INTO deviation (trip_id, delivery_id, type, description)
                VALUES (?, ?, ?::deviation_type, ?) RETURNING id""", Integer.class,
                tripId, deliveryId, type, description);
        return id == null ? 0 : id;
    }

    public void setResult(int id, String result) {
        jdbc.update("UPDATE deviation SET result = ? WHERE id = ?", result, id);
    }

    public void close(int id) {
        jdbc.update("UPDATE deviation SET status = 'closed', closed_at = now() WHERE id = ?", id);
    }
}
