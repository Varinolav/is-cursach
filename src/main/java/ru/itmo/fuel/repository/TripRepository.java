package ru.itmo.fuel.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import ru.itmo.fuel.entity.Trip;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Рейсы. Вызывает функцию check_trip_plan и процедуры approve_trip, complete_trip этапа 2.
 * Строки сложных выборок возвращаются как Map: ключ — имя столбца.
 */
public interface TripRepository extends JpaRepository<Trip, Integer> {

    // ---------- функции и процедуры PL/pgSQL ----------

    /** Нарушения плана рейса: строки rule_code, details (пусто — план допустим). */
    @Query(value = "SELECT rule_code, details FROM check_trip_plan(:tripId)", nativeQuery = true)
    List<Map<String, Object>> checkTripPlan(int tripId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = "CALL approve_trip(:tripId)", nativeQuery = true)
    void approveTrip(int tripId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = "CALL complete_trip(:tripId, CAST(:residualAction AS residual_action))", nativeQuery = true)
    void completeTrip(int tripId, String residualAction);

    // ---------- чтение ----------

    /** Рейсы: все (allTrips) или связанные с нефтебазой, водителем или АЗС пользователя. */
    @Query(value = """
            SELECT t.id, t.status::text AS status, t.planned_start, t.planned_end, t.actual_start, t.actual_end,
                   t.residual_action::text AS residual_action, tk.reg_number, u.full_name AS driver_name,
                   d.name AS depot_name,
                   (SELECT string_agg(s.name, ' → ' ORDER BY ts.seq_no) FROM trip_stop ts
                    JOIN station s ON s.id = ts.station_id WHERE ts.trip_id = t.id) AS route,
                   (SELECT count(*) FROM deviation dv WHERE dv.trip_id = t.id AND dv.status <> 'closed')
                       AS open_deviations
            FROM trip t JOIN truck tk ON tk.id = t.truck_id JOIN app_user u ON u.id = t.driver_id
            JOIN depot d ON d.id = t.depot_id
            WHERE :allTrips OR t.depot_id = CAST(:depotId AS int) OR t.driver_id = :driverId
               OR EXISTS (SELECT 1 FROM trip_stop ts
                          WHERE ts.trip_id = t.id AND ts.station_id = CAST(:stationId AS int))
            ORDER BY t.planned_start DESC, t.id DESC""", nativeQuery = true)
    List<Map<String, Object>> findTrips(boolean allTrips, Integer depotId, int driverId, Integer stationId);

    /** Рейс с машиной, водителем и нефтебазой — для карточки. */
    @Query(value = """
            SELECT t.id, t.truck_id, t.driver_id, t.depot_id, t.status::text AS status,
                   t.planned_start, t.planned_end, t.actual_start, t.actual_end,
                   t.residual_action::text AS residual_action,
                   tk.reg_number, p.has_pump, p.has_meter, p.curb_mass, p.max_gross_mass,
                   u.full_name AS driver_name, d.name AS depot_name
            FROM trip t JOIN truck tk ON tk.id = t.truck_id JOIN truck_parameters p ON p.truck_id = tk.id
            JOIN app_user u ON u.id = t.driver_id JOIN depot d ON d.id = t.depot_id
            WHERE t.id = :id""", nativeQuery = true)
    Map<String, Object> findDetails(int id);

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
                   || ' л, запланировано ' || d.planned_volume || ' л (BR-12)'
            FROM delivery d JOIN trip_stop s ON s.id = d.stop_id
            JOIN request_line rl ON rl.id = d.request_line_id JOIN tank t ON t.id = rl.tank_id
            JOIN station st ON st.id = t.station_id
            WHERE s.trip_id = :tripId AND d.planned_volume > t.available_volume""", nativeQuery = true)
    List<String> findTankOverflows(int tripId);

    // ---------- изменения состояния ----------

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = "UPDATE trip SET status = CAST(:status AS trip_status) WHERE id = :tripId", nativeQuery = true)
    void setStatus(int tripId, String status);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = "UPDATE trip SET status = 'in_progress' WHERE id = :tripId AND status = 'suspended'",
            nativeQuery = true)
    void resumeIfSuspended(int tripId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = "UPDATE trip SET status = 'in_progress', actual_start = now() WHERE id = :tripId",
            nativeQuery = true)
    void markStarted(int tripId);
}
