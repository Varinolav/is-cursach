package ru.itmo.fuel.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import ru.itmo.fuel.entity.RequestLine;

import java.util.List;
import java.util.Map;

/** Строки заявок. */
public interface RequestLineRepository extends JpaRepository<RequestLine, Integer> {
    List<RequestLine> findByRequestIdOrderById(Integer requestId);

    void deleteByRequestId(Integer requestId);

    /** Строки заявки: принятый объём и объём в работе по каждой строке (FR-30). */
    @Query(value = """
            SELECT l.id, l.request_id, l.tank_id, l.min_volume, l.max_volume, l.preferred_volume,
                   l.window_start, l.window_end, l.needs_pump,
                   t.number AS tank_number, p.name AS product_name, t.available_volume AS tank_available,
                   (SELECT coalesce(sum(d.accepted_volume), 0) FROM delivery d
                    WHERE d.request_line_id = l.id AND d.posted_at IS NOT NULL) AS accepted_total,
                   (SELECT coalesce(sum(d.planned_volume), 0) FROM delivery d
                    WHERE d.request_line_id = l.id
                      AND d.status IN ('planned', 'arrived', 'admitted', 'discharging', 'measured'))
                       AS in_work_total
            FROM request_line l JOIN tank t ON t.id = l.tank_id JOIN product p ON p.id = t.product_id
            WHERE l.request_id = :requestId ORDER BY l.id""", nativeQuery = true)
    List<Map<String, Object>> findWithProgress(int requestId);

    /** Строки заявки для планирования: резервуар, АЗС и объём, уже принятый или запланированный в рейсах. */
    @Query(value = """
            SELECT l.id, t.station_id, t.product_id, p.name AS product_name, t.number AS tank_number,
                   l.min_volume, l.max_volume, l.preferred_volume, l.needs_pump,
                   l.window_start, l.window_end, t.available_volume AS tank_available,
                   (SELECT coalesce(sum(coalesce(d.accepted_volume, d.planned_volume)), 0)
                    FROM delivery d
                    WHERE d.request_line_id = l.id AND d.status NOT IN ('cancelled', 'rejected'))
                       AS done_or_planned
            FROM request_line l JOIN tank t ON t.id = l.tank_id JOIN product p ON p.id = t.product_id
            WHERE l.request_id = :requestId ORDER BY l.id""", nativeQuery = true)
    List<Map<String, Object>> findForPlanning(int requestId);
}
