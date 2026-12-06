package ru.itmo.fuel.repository;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Map;

/** Уровень хранения заявок: списки и карточка заявки со степенью исполнения (FR-30). */
@Repository
@RequiredArgsConstructor
public class RequestDao {
    private final JdbcTemplate jdbc;

    /** Заявки с итогами по строкам; stationId и status — необязательные фильтры. */
    public List<Map<String, Object>> findRequests(Integer stationId, String status) {
        return jdbc.queryForList("""
                SELECT r.id, r.station_id, s.name AS station_name, r.status, r.created_at, r.submitted_at,
                       r.comment,
                       (SELECT count(*) FROM request_line l WHERE l.request_id = r.id) AS line_count,
                       (SELECT coalesce(sum(l.min_volume), 0) FROM request_line l WHERE l.request_id = r.id)
                           AS total_min,
                       (SELECT coalesce(sum(l.max_volume), 0) FROM request_line l WHERE l.request_id = r.id)
                           AS total_max
                FROM fuel_request r JOIN station s ON s.id = r.station_id
                WHERE (?::int IS NULL OR r.station_id = ?::int)
                  AND (?::text IS NULL OR r.status::text = ?::text)
                ORDER BY r.created_at DESC, r.id DESC""", stationId, stationId, status, status);
    }

    public Map<String, Object> findRequestDetails(int id) {
        return jdbc.queryForMap("""
                SELECT r.*, s.name AS station_name FROM fuel_request r JOIN station s ON s.id = r.station_id
                WHERE r.id = ?""", id);
    }

    /** Строки заявки: принятый объём и объём в работе по каждой строке. */
    public List<Map<String, Object>> findLinesWithProgress(int requestId) {
        return jdbc.queryForList("""
                SELECT l.*, t.number AS tank_number, p.name AS product_name, t.available_volume AS tank_available,
                       (SELECT coalesce(sum(d.accepted_volume), 0) FROM delivery d
                        WHERE d.request_line_id = l.id AND d.posted_at IS NOT NULL) AS accepted_total,
                       (SELECT coalesce(sum(d.planned_volume), 0) FROM delivery d
                        WHERE d.request_line_id = l.id
                          AND d.status IN ('planned', 'arrived', 'admitted', 'discharging', 'measured'))
                           AS in_work_total
                FROM request_line l JOIN tank t ON t.id = l.tank_id JOIN product p ON p.id = t.product_id
                WHERE l.request_id = ? ORDER BY l.id""", requestId);
    }

    public List<Map<String, Object>> findDeliveries(int requestId) {
        return jdbc.queryForList("""
                SELECT d.id, d.status, d.planned_volume, d.dispensed_volume, d.accepted_volume, d.posted_at,
                       d.request_line_id, s.trip_id, tr.status AS trip_status
                FROM delivery d JOIN trip_stop s ON s.id = d.stop_id JOIN trip tr ON tr.id = s.trip_id
                JOIN request_line l ON l.id = d.request_line_id
                WHERE l.request_id = ? ORDER BY d.id""", requestId);
    }
}
