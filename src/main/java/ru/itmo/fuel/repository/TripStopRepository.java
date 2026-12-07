package ru.itmo.fuel.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import ru.itmo.fuel.dto.TripStopDto;
import ru.itmo.fuel.entity.TripStop;

import java.util.List;

/** Остановки рейсов на АЗС. */
public interface TripStopRepository extends JpaRepository<TripStop, Integer> {

    @Query("""
            SELECT new ru.itmo.fuel.dto.TripStopDto(ts.id, ts.seqNo, ts.stationId, s.name, s.address,
                   ts.plannedArrival, ts.actualArrival)
            FROM TripStop ts JOIN Station s ON s.id = ts.stationId
            WHERE ts.tripId = :tripId ORDER BY ts.seqNo""")
    List<TripStopDto> findDtosByTrip(int tripId);

    boolean existsByTripIdAndStationId(Integer tripId, Integer stationId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = "UPDATE trip_stop SET actual_arrival = now() WHERE id = :stopId", nativeQuery = true)
    void markArrival(int stopId);
}
