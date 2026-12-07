package ru.itmo.fuel.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import ru.itmo.fuel.dto.DeviationDto;
import ru.itmo.fuel.entity.Deviation;

import java.math.BigDecimal;
import java.util.List;

/** Отклонения. Вызывает процедуру resolve_deviation этапа 2. */
public interface DeviationRepository extends JpaRepository<Deviation, Integer> {

    /** Решение по отклонению: процедура перестраивает оставшуюся часть плана или отклоняет решение. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = """
            CALL resolve_deviation(:deviationId, CAST(:decision AS deviation_decision), CAST(:volume AS numeric))""",
            nativeQuery = true)
    void resolveDeviation(int deviationId, String decision, BigDecimal volume);

    /** Все отклонения: сначала незакрытые, новые выше. */
    @Query("""
            SELECT new ru.itmo.fuel.dto.DeviationDto(dv.id, dv.tripId, dv.deliveryId, dv.type, dv.description,
                   dv.status, dv.decision, dv.result, dv.registeredAt, dv.decidedAt, dv.closedAt, t.status,
                   tk.regNumber, d.plannedVolume, s.name)
            FROM Deviation dv JOIN Trip t ON t.id = dv.tripId JOIN Truck tk ON tk.id = t.truckId
            LEFT JOIN Delivery d ON d.id = dv.deliveryId LEFT JOIN TripStop ts ON ts.id = d.stopId
            LEFT JOIN Station s ON s.id = ts.stationId
            ORDER BY CASE WHEN dv.status = 'closed' THEN 1 ELSE 0 END, dv.registeredAt DESC""")
    List<DeviationDto> findAllDtos();

    @Query("""
            SELECT new ru.itmo.fuel.dto.DeviationDto(dv.id, dv.tripId, dv.deliveryId, dv.type, dv.description,
                   dv.status, dv.decision, dv.result, dv.registeredAt, dv.decidedAt, dv.closedAt, t.status,
                   tk.regNumber, d.plannedVolume, s.name)
            FROM Deviation dv JOIN Trip t ON t.id = dv.tripId JOIN Truck tk ON tk.id = t.truckId
            LEFT JOIN Delivery d ON d.id = dv.deliveryId LEFT JOIN TripStop ts ON ts.id = d.stopId
            LEFT JOIN Station s ON s.id = ts.stationId
            WHERE dv.tripId = :tripId ORDER BY dv.id""")
    List<DeviationDto> findDtosByTrip(int tripId);

    long countByTripIdAndStatus(Integer tripId, String status);

    boolean existsByTripIdAndTypeAndStatusIn(Integer tripId, String type, List<String> statuses);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = "UPDATE deviation SET result = :result WHERE id = :id", nativeQuery = true)
    void setResult(int id, String result);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = "UPDATE deviation SET status = 'closed', closed_at = now() WHERE id = :id", nativeQuery = true)
    void close(int id);
}
