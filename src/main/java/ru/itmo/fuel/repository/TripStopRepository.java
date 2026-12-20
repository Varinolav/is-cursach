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

    /** Предыдущие остановки рейса, на которых слив ещё не завершён (поставки до замера). */
    @Query(value = """
            SELECT prev.seq_no || '. ' || st.name
            FROM trip_stop cur JOIN trip_stop prev ON prev.trip_id = cur.trip_id AND prev.seq_no < cur.seq_no
            JOIN station st ON st.id = prev.station_id
            WHERE cur.id = :stopId
              AND EXISTS (SELECT 1 FROM delivery d WHERE d.stop_id = prev.id
                          AND d.status IN ('planned', 'arrived', 'admitted', 'discharging'))
            ORDER BY prev.seq_no""", nativeQuery = true)
    List<String> findUnfinishedPreviousStops(int stopId);

    @Modifying
    @Query(value = "UPDATE trip_stop SET actual_arrival = now() WHERE id = :stopId", nativeQuery = true)
    void markArrival(int stopId);
}
