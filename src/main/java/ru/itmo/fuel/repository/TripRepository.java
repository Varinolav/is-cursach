package ru.itmo.fuel.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import ru.itmo.fuel.dto.PlanViolationDto;
import ru.itmo.fuel.dto.TripSummaryDto;
import ru.itmo.fuel.entity.Trip;

import java.util.List;

/** Рейсы. Вызывает функцию check_trip_plan и процедуры approve_trip, complete_trip этапа 2. */
public interface TripRepository extends JpaRepository<Trip, Integer> {

    // ---------- функции и процедуры PL/pgSQL ----------

    /** Нарушения плана рейса (пустой список — план допустим). */
    @Query(value = "SELECT rule_code, details FROM check_trip_plan(:tripId)", nativeQuery = true)
    List<PlanViolationDto> checkTripPlan(int tripId);

    @Modifying
    @Query(value = "CALL approve_trip(:tripId)", nativeQuery = true)
    void approveTrip(int tripId);

    @Modifying
    @Query(value = "CALL complete_trip(:tripId, CAST(:residualAction AS residual_action))", nativeQuery = true)
    void completeTrip(int tripId, String residualAction);

    // ---------- чтение ----------

    /** Рейсы: все (allTrips) или связанные с нефтебазой, водителем или АЗС пользователя; activeOnly — без черновиков, завершённых и отменённых. */
    @Query("""
            SELECT new ru.itmo.fuel.dto.TripSummaryDto(t.id, t.status, t.plannedStart, t.plannedEnd,
                   t.actualStart, t.actualEnd, t.residualAction, tk.regNumber, u.fullName, d.name,
                   (SELECT listagg(s.name, ' → ') WITHIN GROUP (ORDER BY ts.seqNo)
                    FROM TripStop ts JOIN Station s ON s.id = ts.stationId WHERE ts.tripId = t.id),
                   (SELECT count(dv) FROM Deviation dv WHERE dv.tripId = t.id AND dv.status <> 'closed'))
            FROM Trip t JOIN Truck tk ON tk.id = t.truckId JOIN AppUser u ON u.id = t.driverId
            JOIN Depot d ON d.id = t.depotId
            WHERE (:allTrips = true OR t.depotId = :depotId OR t.driverId = :driverId
               OR EXISTS (SELECT 1 FROM TripStop ts WHERE ts.tripId = t.id AND ts.stationId = :stationId))
              AND (:activeOnly = false OR t.status IN ('approved', 'loading', 'ready', 'in_progress', 'suspended'))
            ORDER BY t.plannedStart DESC, t.id DESC""")
    List<TripSummaryDto> findSummaries(boolean allTrips, Integer depotId, Integer driverId, Integer stationId,
                                       boolean activeOnly);

    // ---------- актуальность плана перед утверждением ----------

    @Query(value = """
            SELECT 'Бензовоз ' || tk.reg_number || ' недоступен' FROM trip t JOIN truck tk ON tk.id = t.truck_id
            WHERE t.id = :tripId AND NOT tk.is_available""", nativeQuery = true)
    List<String> findUnavailableTruck(int tripId);

    @Query(value = """
            SELECT 'Заявка ' || r.id || ' в статусе ' || r.status || ' и не может быть запланирована'
            FROM delivery d JOIN trip_stop s ON s.id = d.stop_id
            JOIN request_line rl ON rl.id = d.request_line_id JOIN fuel_request r ON r.id = rl.request_id
            WHERE s.trip_id = :tripId AND r.status NOT IN ('submitted', 'partially_done', 'planned')""",
            nativeQuery = true)
    List<String> findUnplannableRequests(int tripId);

    @Query(value = """
            SELECT 'Резервуар ' || t.number || ' (' || st.name || '): доступно ' || t.available_volume
                   || ' л, запланировано ' || sum(d.planned_volume) || ' л (BR-12)'
            FROM delivery d JOIN trip_stop s ON s.id = d.stop_id
            JOIN request_line rl ON rl.id = d.request_line_id JOIN tank t ON t.id = rl.tank_id
            JOIN station st ON st.id = t.station_id
            WHERE s.trip_id = :tripId AND d.status <> 'cancelled'
            GROUP BY t.id, t.number, st.name, t.available_volume
            HAVING sum(d.planned_volume) > t.available_volume""", nativeQuery = true)
    List<String> findTankOverflows(int tripId);

    /** Продукты, которых на нефтебазе рейса уже не хватает для плановой загрузки. */
    @Query(value = """
            SELECT 'На нефтебазе недостаточно продукта ' || p.name || ': есть '
                   || coalesce(dp.available_volume, 0) || ' л, в плане ' || sum(l.planned_volume) || ' л'
            FROM compartment_load l JOIN trip t ON t.id = l.trip_id JOIN product p ON p.id = l.product_id
            LEFT JOIN depot_product dp ON dp.depot_id = t.depot_id AND dp.product_id = l.product_id
            WHERE l.trip_id = :tripId
            GROUP BY p.id, p.name, dp.available_volume
            HAVING sum(l.planned_volume) > coalesce(dp.available_volume, 0)""", nativeQuery = true)
    List<String> findDepotShortages(int tripId);

    // ---------- изменения состояния ----------

    @Modifying
    @Query(value = "UPDATE trip SET status = CAST(:status AS trip_status) WHERE id = :tripId", nativeQuery = true)
    void setStatus(int tripId, String status);

    @Modifying
    @Query(value = "UPDATE trip SET status = 'in_progress' WHERE id = :tripId AND status = 'suspended'",
            nativeQuery = true)
    void resumeIfSuspended(int tripId);

    @Modifying
    @Query(value = "UPDATE trip SET status = 'in_progress', actual_start = now() WHERE id = :tripId",
            nativeQuery = true)
    void markStarted(int tripId);
}
