package ru.itmo.fuel.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import ru.itmo.fuel.entity.TripStop;

import java.util.List;
import java.util.Map;

/** Остановки рейсов на АЗС. */
public interface TripStopRepository extends JpaRepository<TripStop, Integer> {

    @Query(value = """
            SELECT ts.id, ts.trip_id, ts.station_id, ts.seq_no, ts.planned_arrival, ts.actual_arrival,
                   s.name AS station_name, s.address
            FROM trip_stop ts JOIN station s ON s.id = ts.station_id
            WHERE ts.trip_id = :tripId ORDER BY ts.seq_no""", nativeQuery = true)
    List<Map<String, Object>> findByTrip(int tripId);

    boolean existsByTripIdAndStationId(Integer tripId, Integer stationId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = "UPDATE trip_stop SET actual_arrival = now() WHERE id = :stopId", nativeQuery = true)
    void markArrival(int stopId);
}
