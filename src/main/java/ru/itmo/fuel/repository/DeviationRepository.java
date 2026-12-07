package ru.itmo.fuel.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import ru.itmo.fuel.entity.Deviation;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/** Отклонения. Вызывает процедуру resolve_deviation этапа 2. */
public interface DeviationRepository extends JpaRepository<Deviation, Integer> {

    /** Решение по отклонению: процедура перестраивает оставшуюся часть плана или отклоняет решение. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = """
            CALL resolve_deviation(:deviationId, CAST(:decision AS deviation_decision), CAST(:volume AS numeric))""",
            nativeQuery = true)
    void resolveDeviation(int deviationId, String decision, BigDecimal volume);

    @Query(value = """
            SELECT dv.id, dv.trip_id, dv.delivery_id, dv.type::text AS type, dv.description,
                   dv.status::text AS status, dv.decision::text AS decision, dv.result,
                   dv.registered_at, dv.decided_at, dv.closed_at,
                   t.status::text AS trip_status, t.depot_id, t.driver_id, tk.reg_number,
                   d.planned_volume AS delivery_planned, s.name AS station_name
            FROM deviation dv JOIN trip t ON t.id = dv.trip_id JOIN truck tk ON tk.id = t.truck_id
            LEFT JOIN delivery d ON d.id = dv.delivery_id
            LEFT JOIN trip_stop ts ON ts.id = d.stop_id LEFT JOIN station s ON s.id = ts.station_id
            ORDER BY dv.status = 'closed', dv.registered_at DESC""", nativeQuery = true)
    List<Map<String, Object>> findAllWithTrip();

    @Query(value = """
            SELECT id, trip_id, delivery_id, type::text AS type, description, status::text AS status,
                   decision::text AS decision, result, registered_at, decided_at, closed_at
            FROM deviation WHERE trip_id = :tripId ORDER BY id""", nativeQuery = true)
    List<Map<String, Object>> findByTrip(int tripId);

    long countByTripIdAndStatus(Integer tripId, String status);

    boolean existsByTripIdAndTypeAndStatusIn(Integer tripId, String type, List<String> statuses);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = "UPDATE deviation SET result = :result WHERE id = :id", nativeQuery = true)
    void setResult(int id, String result);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = "UPDATE deviation SET status = 'closed', closed_at = now() WHERE id = :id", nativeQuery = true)
    void close(int id);
}
