package ru.itmo.fuel.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import ru.itmo.fuel.entity.Delivery;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;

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

    /** Поставка вместе с рейсом, АЗС и резервуаром. */
    @Query(value = """
            SELECT d.id, d.stop_id, d.request_line_id, d.compartment_load_id, d.status::text AS status,
                   d.planned_volume, d.dispensed_volume, d.accepted_volume,
                   s.trip_id, s.station_id, rl.tank_id, t.available_volume AS tank_available
            FROM delivery d JOIN trip_stop s ON s.id = d.stop_id
            JOIN request_line rl ON rl.id = d.request_line_id JOIN tank t ON t.id = rl.tank_id
            WHERE d.id = :id""", nativeQuery = true)
    Optional<Map<String, Object>> findWithTrip(int id);

    @Query(value = """
            SELECT d.id, d.stop_id, d.request_line_id, d.compartment_load_id, d.status::text AS status,
                   d.planned_volume, d.dispensed_volume, d.accepted_volume, d.started_at, d.finished_at, d.posted_at,
                   c.number AS compartment_number, p.name AS product_name, t.number AS tank_number,
                   t.id AS tank_id, t.available_volume AS tank_available, t.current_volume AS tank_current,
                   t.capacity AS tank_capacity, rl.request_id, rl.needs_pump, l.discharge_mode::text AS discharge_mode
            FROM delivery d JOIN compartment_load l ON l.id = d.compartment_load_id
            JOIN compartment c ON c.id = l.compartment_id JOIN product p ON p.id = l.product_id
            JOIN request_line rl ON rl.id = d.request_line_id JOIN tank t ON t.id = rl.tank_id
            WHERE d.stop_id = :stopId ORDER BY d.id""", nativeQuery = true)
    List<Map<String, Object>> findByStop(int stopId);

    /** Поставки рейса по порядку остановок — оставшийся план после решения по отклонению. */
    @Query(value = """
            SELECT d.id, d.status::text AS status, d.planned_volume, s.seq_no, st.name AS station_name,
                   c.number AS compartment_number
            FROM delivery d JOIN trip_stop s ON s.id = d.stop_id JOIN station st ON st.id = s.station_id
            JOIN compartment_load l ON l.id = d.compartment_load_id
            JOIN compartment c ON c.id = l.compartment_id
            WHERE s.trip_id = :tripId ORDER BY s.seq_no, d.id""", nativeQuery = true)
    List<Map<String, Object>> findByTrip(int tripId);

    @Query(value = """
            SELECT d.id, d.status::text AS status, d.planned_volume, d.dispensed_volume, d.accepted_volume,
                   d.posted_at, d.request_line_id, s.trip_id, tr.status::text AS trip_status
            FROM delivery d JOIN trip_stop s ON s.id = d.stop_id JOIN trip tr ON tr.id = s.trip_id
            JOIN request_line l ON l.id = d.request_line_id
            WHERE l.request_id = :requestId ORDER BY d.id""", nativeQuery = true)
    List<Map<String, Object>> findByRequest(int requestId);

    @Query(value = """
            SELECT DISTINCT rl.request_id FROM delivery d JOIN trip_stop s ON s.id = d.stop_id
            JOIN request_line rl ON rl.id = d.request_line_id WHERE s.trip_id = :tripId""", nativeQuery = true)
    List<Integer> findRequestIdsByTrip(int tripId);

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
