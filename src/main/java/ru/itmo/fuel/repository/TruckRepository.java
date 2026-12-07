package ru.itmo.fuel.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import ru.itmo.fuel.dto.AvailableTruckDto;
import ru.itmo.fuel.dto.TruckDto;
import ru.itmo.fuel.entity.Truck;

import java.time.OffsetDateTime;
import java.util.List;

/** Бензовозы. Вызывает функцию available_trucks этапа 2. */
public interface TruckRepository extends JpaRepository<Truck, Integer> {

    /** Бензовозы, свободные в интервале времени: функция available_trucks (FR-16). */
    @Query(value = """
            SELECT truck_id, reg_number, total_capacity, has_pump, has_meter
            FROM available_trucks(:from, :to)""", nativeQuery = true)
    List<AvailableTruckDto> findAvailable(OffsetDateTime from, OffsetDateTime to);

    @Query(value = "SELECT truck_id FROM available_trucks(:from, :to)", nativeQuery = true)
    List<Integer> findAvailableIds(OffsetDateTime from, OffsetDateTime to);

    /** Бензовозы с параметрами и суммарной вместимостью отсеков. */
    @Query("""
            SELECT new ru.itmo.fuel.dto.TruckDto(t.id, t.regNumber, t.available, p.curbMass, p.maxGrossMass,
                   p.hasPump, p.hasMeter,
                   (SELECT coalesce(sum(c.capacity), 0) FROM Compartment c WHERE c.truckId = t.id))
            FROM Truck t JOIN TruckParameters p ON p.truckId = t.id
            ORDER BY t.id""")
    List<TruckDto> findAllDtos();
}
