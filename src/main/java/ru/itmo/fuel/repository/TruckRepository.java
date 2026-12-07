package ru.itmo.fuel.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import ru.itmo.fuel.entity.Truck;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

/** Бензовозы. Вызывает функцию available_trucks этапа 2. */
public interface TruckRepository extends JpaRepository<Truck, Integer> {

    /** Бензовозы, свободные в интервале времени: функция available_trucks (FR-16). */
    @Query(value = "SELECT * FROM available_trucks(:from, :to)", nativeQuery = true)
    List<Map<String, Object>> findAvailable(OffsetDateTime from, OffsetDateTime to);

    @Query(value = "SELECT truck_id FROM available_trucks(:from, :to)", nativeQuery = true)
    List<Integer> findAvailableIds(OffsetDateTime from, OffsetDateTime to);

    /** Бензовозы с параметрами и суммарной вместимостью отсеков. */
    @Query(value = """
            SELECT t.id, t.reg_number, t.is_available AS available, p.curb_mass, p.max_gross_mass,
                   p.has_pump, p.has_meter,
                   (SELECT coalesce(sum(capacity), 0) FROM compartment c WHERE c.truck_id = t.id)
                       AS total_capacity
            FROM truck t JOIN truck_parameters p ON p.truck_id = t.id
            ORDER BY t.id""", nativeQuery = true)
    List<Map<String, Object>> findAllWithParameters();
}
