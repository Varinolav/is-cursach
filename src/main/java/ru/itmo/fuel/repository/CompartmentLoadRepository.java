package ru.itmo.fuel.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import ru.itmo.fuel.entity.CompartmentLoad;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/** Загрузка отсеков в рейсах. */
public interface CompartmentLoadRepository extends JpaRepository<CompartmentLoad, Integer> {

    @Query(value = """
            SELECT l.id, l.trip_id, l.compartment_id, l.product_id, l.discharge_mode::text AS discharge_mode,
                   l.planned_volume, l.actual_volume, l.current_volume,
                   c.number AS compartment_number, c.capacity, p.name AS product_name
            FROM compartment_load l JOIN compartment c ON c.id = l.compartment_id
            JOIN product p ON p.id = l.product_id
            WHERE l.trip_id = :tripId ORDER BY c.number""", nativeQuery = true)
    List<Map<String, Object>> findByTrip(int tripId);

    @Query(value = """
            SELECT 'Отсек ' || c.number || ': не указан фактический объём'
            FROM compartment_load l JOIN compartment c ON c.id = l.compartment_id
            WHERE l.trip_id = :tripId AND l.actual_volume IS NULL""", nativeQuery = true)
    List<String> findWithoutActualVolume(int tripId);

    @Query(value = """
            SELECT 'Отсек ' || c.number || ': план ' || l.planned_volume || ' л, факт ' || l.actual_volume || ' л'
            FROM compartment_load l JOIN compartment c ON c.id = l.compartment_id
            WHERE l.trip_id = :tripId AND l.actual_volume IS NOT NULL AND l.actual_volume <> l.planned_volume
            ORDER BY c.number""", nativeQuery = true)
    List<String> findMismatches(int tripId);

    /** Фактически загруженный объём по продуктам: строки product_id, volume. */
    @Query(value = """
            SELECT product_id, sum(actual_volume) AS volume FROM compartment_load
            WHERE trip_id = :tripId GROUP BY product_id""", nativeQuery = true)
    List<Map<String, Object>> sumActualByProduct(int tripId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = "UPDATE compartment_load SET actual_volume = :volume WHERE id = :loadId AND trip_id = :tripId",
            nativeQuery = true)
    int setActualVolume(int tripId, int loadId, BigDecimal volume);
}
