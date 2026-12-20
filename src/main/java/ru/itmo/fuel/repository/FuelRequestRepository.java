package ru.itmo.fuel.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import ru.itmo.fuel.dto.RequestSummaryDto;
import ru.itmo.fuel.entity.FuelRequest;

import java.util.List;

/** Заявки АЗС. */
public interface FuelRequestRepository extends JpaRepository<FuelRequest, Integer> {

    /** Заявки с итогами по строкам; stationId и status — необязательные фильтры. */
    @Query("""
            SELECT new ru.itmo.fuel.dto.RequestSummaryDto(r.id, r.stationId, s.name, r.status, r.createdAt,
                   r.submittedAt, r.comment,
                   (SELECT count(l) FROM RequestLine l WHERE l.requestId = r.id),
                   (SELECT coalesce(sum(l.minVolume), 0) FROM RequestLine l WHERE l.requestId = r.id),
                   (SELECT coalesce(sum(l.maxVolume), 0) FROM RequestLine l WHERE l.requestId = r.id))
            FROM FuelRequest r JOIN Station s ON s.id = r.stationId
            WHERE (:stationId IS NULL OR r.stationId = :stationId)
              AND (cast(:status AS String) IS NULL OR cast(r.status AS String) = cast(:status AS String))
            ORDER BY r.createdAt DESC, r.id DESC""")
    List<RequestSummaryDto> findSummaries(Integer stationId, String status);

    /** Заявки рейса переходят в исполнение при выезде бензовоза. */
    @Modifying
    @Query(value = """
            UPDATE fuel_request SET status = 'in_progress'
            WHERE status = 'planned' AND id IN (
                SELECT rl.request_id FROM delivery d JOIN trip_stop s ON s.id = d.stop_id
                JOIN request_line rl ON rl.id = d.request_line_id
                WHERE s.trip_id = :tripId AND d.status <> 'cancelled')""", nativeQuery = true)
    void markInProgressByTrip(int tripId);

    /** Запланированная заявка без действующих поставок снова ожидает планирования. */
    @Modifying
    @Query(value = """
            UPDATE fuel_request r SET status = 'submitted'
            WHERE r.id = :requestId AND r.status = 'planned'
              AND NOT EXISTS (SELECT 1 FROM delivery d JOIN request_line rl ON rl.id = d.request_line_id
                              WHERE rl.request_id = r.id AND d.status <> 'cancelled')""", nativeQuery = true)
    void returnToSubmittedIfUnplanned(int requestId);

    /**
     * Пересчёт состояния заявки после отмены поставки по отклонению: если действующих поставок не осталось,
     * заявка исполнена (принят минимум по всем строкам), частично исполнена или снова ожидает планирования.
     */
    @Modifying
    @Query(value = """
            UPDATE fuel_request r SET status = CAST(CASE
                WHEN NOT EXISTS (
                    SELECT 1 FROM request_line l
                    WHERE l.request_id = r.id
                      AND l.min_volume > (SELECT coalesce(sum(x.accepted_volume), 0) FROM delivery x
                                          WHERE x.request_line_id = l.id AND x.posted_at IS NOT NULL)) THEN 'done'
                WHEN EXISTS (
                    SELECT 1 FROM delivery x JOIN request_line l ON l.id = x.request_line_id
                    WHERE l.request_id = r.id AND x.posted_at IS NOT NULL) THEN 'partially_done'
                ELSE 'submitted' END AS request_status)
            WHERE r.id = (SELECT rl.request_id FROM delivery d JOIN request_line rl ON rl.id = d.request_line_id
                          WHERE d.id = :deliveryId)
              AND r.status IN ('planned', 'in_progress')
              AND NOT EXISTS (SELECT 1 FROM delivery x JOIN request_line l ON l.id = x.request_line_id
                              WHERE l.request_id = r.id
                                AND x.status IN ('planned', 'arrived', 'admitted', 'discharging', 'measured'))""",
            nativeQuery = true)
    void refreshAfterCancelledDelivery(int deliveryId);
}
