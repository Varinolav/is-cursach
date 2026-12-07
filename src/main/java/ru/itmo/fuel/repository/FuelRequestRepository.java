package ru.itmo.fuel.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import ru.itmo.fuel.entity.FuelRequest;

import java.util.List;
import java.util.Map;

/** Заявки АЗС. */
public interface FuelRequestRepository extends JpaRepository<FuelRequest, Integer> {

    /** Заявки с итогами по строкам; stationId и status — необязательные фильтры. */
    @Query(value = """
            SELECT r.id, r.station_id, s.name AS station_name, r.status::text AS status, r.created_at,
                   r.submitted_at, r.comment,
                   (SELECT count(*) FROM request_line l WHERE l.request_id = r.id) AS line_count,
                   (SELECT coalesce(sum(l.min_volume), 0) FROM request_line l WHERE l.request_id = r.id)
                       AS total_min,
                   (SELECT coalesce(sum(l.max_volume), 0) FROM request_line l WHERE l.request_id = r.id)
                       AS total_max
            FROM fuel_request r JOIN station s ON s.id = r.station_id
            WHERE (CAST(:stationId AS int) IS NULL OR r.station_id = CAST(:stationId AS int))
              AND (CAST(:status AS text) IS NULL OR r.status::text = CAST(:status AS text))
            ORDER BY r.created_at DESC, r.id DESC""", nativeQuery = true)
    List<Map<String, Object>> findWithTotals(Integer stationId, String status);

    @Query(value = """
            SELECT r.id, r.station_id, s.name AS station_name, r.status::text AS status, r.created_at,
                   r.submitted_at, r.comment
            FROM fuel_request r JOIN station s ON s.id = r.station_id
            WHERE r.id = :id""", nativeQuery = true)
    Map<String, Object> findDetails(int id);

    /** Заявки рейса переходят в исполнение при выезде бензовоза. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = """
            UPDATE fuel_request SET status = 'in_progress'
            WHERE status = 'planned' AND id IN (
                SELECT rl.request_id FROM delivery d JOIN trip_stop s ON s.id = d.stop_id
                JOIN request_line rl ON rl.id = d.request_line_id
                WHERE s.trip_id = :tripId AND d.status <> 'cancelled')""", nativeQuery = true)
    void markInProgressByTrip(int tripId);

    /** Запланированная заявка без действующих поставок снова ожидает планирования. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = """
            
            UPDATE fuel_request r SET status = 'submitted'
            WHERE r.id = :requestId AND r.status = 'planned'
              AND NOT EXISTS (SELECT 1 FROM delivery d JOIN request_line rl ON rl.id = d.request_line_id
                              WHERE rl.request_id = r.id AND d.status <> 'cancelled')""", nativeQuery = true)
    void returnToSubmittedIfUnplanned(int requestId);
}
