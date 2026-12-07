package ru.itmo.fuel.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import ru.itmo.fuel.dto.CompartmentLoadDto;
import ru.itmo.fuel.entity.CompartmentLoad;

import java.math.BigDecimal;
import java.util.List;

/** Загрузка отсеков в рейсах. */
public interface CompartmentLoadRepository extends JpaRepository<CompartmentLoad, Integer> {

    List<CompartmentLoad> findByTripId(Integer tripId);

    @Query("""
            SELECT new ru.itmo.fuel.dto.CompartmentLoadDto(l.id, l.compartmentId, c.number, c.capacity,
                   l.productId, p.name, l.dischargeMode, l.plannedVolume, l.actualVolume, l.currentVolume)
            FROM CompartmentLoad l JOIN Compartment c ON c.id = l.compartmentId JOIN Product p ON p.id = l.productId
            WHERE l.tripId = :tripId ORDER BY c.number""")
    List<CompartmentLoadDto> findDtosByTrip(int tripId);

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

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = "UPDATE compartment_load SET actual_volume = :volume WHERE id = :loadId AND trip_id = :tripId",
            nativeQuery = true)
    int setActualVolume(int tripId, int loadId, BigDecimal volume);
}
