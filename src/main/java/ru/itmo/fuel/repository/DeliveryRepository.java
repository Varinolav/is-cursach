package ru.itmo.fuel.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import ru.itmo.fuel.dto.DeliveryDto;
import ru.itmo.fuel.dto.PreviewDeliveryDto;
import ru.itmo.fuel.dto.RequestDeliveryDto;
import ru.itmo.fuel.entity.Delivery;

import java.math.BigDecimal;
import java.util.List;

/** Поставки. Вызывает процедуры admit_discharge и accept_delivery этапа 2. */
public interface DeliveryRepository extends JpaRepository<Delivery, Integer> {

    // ---------- процедуры PL/pgSQL ----------

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = "CALL admit_discharge(:deliveryId)", nativeQuery = true)
    void admitDischarge(int deliveryId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = "CALL accept_delivery(:deliveryId, :volume)", nativeQuery = true)
    void acceptDelivery(int deliveryId, BigDecimal volume);

    // ---------- чтение ----------

    @Query("""
            SELECT new ru.itmo.fuel.dto.DeliveryDto(d.id, d.status, d.plannedVolume, d.dispensedVolume,
                   d.acceptedVolume, d.startedAt, d.finishedAt, d.postedAt, rl.requestId, d.requestLineId,
                   t.id, t.number, t.availableVolume, t.currentVolume, t.capacity, c.number, p.name,
                   l.dischargeMode, rl.needsPump)
            FROM Delivery d JOIN CompartmentLoad l ON l.id = d.compartmentLoadId
            JOIN Compartment c ON c.id = l.compartmentId JOIN Product p ON p.id = l.productId
            JOIN RequestLine rl ON rl.id = d.requestLineId JOIN Tank t ON t.id = rl.tankId
            WHERE d.stopId = :stopId ORDER BY d.id""")
    List<DeliveryDto> findDtosByStop(int stopId);

    /** Поставки рейса по порядку остановок — оставшийся план после решения по отклонению. */
    @Query("""
            SELECT new ru.itmo.fuel.dto.PreviewDeliveryDto(d.id, d.status, d.plannedVolume, s.seqNo, st.name,
                   c.number)
            FROM Delivery d JOIN TripStop s ON s.id = d.stopId JOIN Station st ON st.id = s.stationId
            JOIN CompartmentLoad l ON l.id = d.compartmentLoadId JOIN Compartment c ON c.id = l.compartmentId
            WHERE s.tripId = :tripId ORDER BY s.seqNo, d.id""")
    List<PreviewDeliveryDto> findPreviewByTrip(int tripId);

    @Query("""
            SELECT new ru.itmo.fuel.dto.RequestDeliveryDto(d.id, d.status, d.plannedVolume, d.dispensedVolume,
                   d.acceptedVolume, d.postedAt, d.requestLineId, s.tripId, tr.status)
            FROM Delivery d JOIN TripStop s ON s.id = d.stopId JOIN Trip tr ON tr.id = s.tripId
            JOIN RequestLine l ON l.id = d.requestLineId
            WHERE l.requestId = :requestId ORDER BY d.id""")
    List<RequestDeliveryDto> findDtosByRequest(int requestId);

    @Query("""
            SELECT DISTINCT rl.requestId FROM Delivery d JOIN TripStop s ON s.id = d.stopId
            JOIN RequestLine rl ON rl.id = d.requestLineId WHERE s.tripId = :tripId""")
    List<Integer> findRequestIdsByTrip(int tripId);

    /** Объём по строке заявки, который уже принят или запланирован в действующих рейсах. */
    @Query("""
            SELECT coalesce(sum(coalesce(d.acceptedVolume, d.plannedVolume)), 0) FROM Delivery d
            WHERE d.requestLineId = :requestLineId AND d.status NOT IN ('cancelled', 'rejected')""")
    BigDecimal sumDoneOrPlanned(int requestLineId);

    // ---------- изменения состояния ----------

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = "UPDATE delivery SET status = 'arrived' WHERE stop_id = :stopId AND status = 'planned'",
            nativeQuery = true)
    void markArrived(int stopId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = "UPDATE delivery SET status = 'discharging', started_at = now() WHERE id = :deliveryId",
            nativeQuery = true)
    void startDischarge(int deliveryId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = """
            UPDATE delivery SET status = 'measured', dispensed_volume = :volume, finished_at = now()
            WHERE id = :deliveryId""", nativeQuery = true)
    void finishDischarge(int deliveryId, BigDecimal volume);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = """
            UPDATE delivery SET status = 'cancelled'
            WHERE stop_id IN (SELECT id FROM trip_stop WHERE trip_id = :tripId)""", nativeQuery = true)
    void cancelByTrip(int tripId);
}
