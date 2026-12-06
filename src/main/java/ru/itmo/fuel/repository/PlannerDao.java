package ru.itmo.fuel.repository;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

/**
 * Уровень хранения для планирования рейса (UC-01): исходные данные заявок, нефтебазы и бензовозов,
 * функция available_trucks этапа 2 и запись черновика рейса.
 */
@Repository
@RequiredArgsConstructor
public class PlannerDao {
    private final JdbcTemplate jdbc;

    /** Строка заявки с резервуаром и объёмом, который уже принят или запланирован в других рейсах. */
    public record RequestLineRow(int id, int stationId, int productId, String productName, int tankNumber,
                                 double minVolume, double maxVolume, BigDecimal preferredVolume, boolean needsPump,
                                 OffsetDateTime windowStart, OffsetDateTime windowEnd, double tankAvailable,
                                 double doneOrPlanned) {
    }

    /** Нефтебаза или АЗС: координаты и время обслуживания. */
    public record PointRow(int id, String name, double latitude, double longitude, int serviceMinutes) {
    }

    public record TruckRow(int id, String regNumber, boolean hasPump, boolean hasMeter) {
    }

    public record CompartmentRow(int id, int number, double capacity) {
    }

    /** Допустимый интервал объёма из compartment_fill_rule. */
    public record VolumeRange(double min, double max) {
    }

    // ---------- функции PL/pgSQL ----------

    /** Бензовозы, свободные в интервале времени: функция available_trucks (FR-16). */
    public List<Integer> availableTrucks(OffsetDateTime from, OffsetDateTime to) {
        return jdbc.queryForList("SELECT truck_id FROM available_trucks(?, ?)", Integer.class, from, to);
    }

    // ---------- исходные данные ----------

    public Optional<String> findRequestStatus(int requestId) {
        List<String> rows = jdbc.queryForList("SELECT status::text FROM fuel_request WHERE id = ?",
                String.class, requestId);
        return rows.stream().findFirst();
    }

    public List<RequestLineRow> findRequestLines(int requestId) {
        return jdbc.query("""
                SELECT l.id, t.station_id, t.product_id, p.name AS product_name, t.number AS tank_number,
                       l.min_volume, l.max_volume, l.preferred_volume, l.needs_pump,
                       l.window_start, l.window_end, t.available_volume,
                       (SELECT coalesce(sum(coalesce(d.accepted_volume, d.planned_volume)), 0)
                        FROM delivery d
                        WHERE d.request_line_id = l.id AND d.status NOT IN ('cancelled', 'rejected'))
                           AS done_or_planned
                FROM request_line l JOIN tank t ON t.id = l.tank_id JOIN product p ON p.id = t.product_id
                WHERE l.request_id = ? ORDER BY l.id""",
                (rs, i) -> new RequestLineRow(rs.getInt("id"), rs.getInt("station_id"), rs.getInt("product_id"),
                        rs.getString("product_name"), rs.getInt("tank_number"), rs.getDouble("min_volume"),
                        rs.getDouble("max_volume"), rs.getBigDecimal("preferred_volume"), rs.getBoolean("needs_pump"),
                        rs.getObject("window_start", OffsetDateTime.class),
                        rs.getObject("window_end", OffsetDateTime.class),
                        rs.getDouble("available_volume"), rs.getDouble("done_or_planned")),
                requestId);
    }

    /** Запас продукта на нефтебазе; 0 — если продукт там не хранится. */
    public double depotStock(int depotId, int productId) {
        List<Double> stock = jdbc.queryForList(
                "SELECT available_volume::float8 FROM depot_product WHERE depot_id = ? AND product_id = ?",
                Double.class, depotId, productId);
        return stock.isEmpty() ? 0 : stock.get(0);
    }

    public Optional<PointRow> findDepot(int depotId) {
        return jdbc.query("SELECT id, name, latitude, longitude FROM depot WHERE id = ?",
                (rs, i) -> new PointRow(rs.getInt("id"), rs.getString("name"), rs.getDouble("latitude"),
                        rs.getDouble("longitude"), 0), depotId).stream().findFirst();
    }

    public PointRow findStation(int stationId) {
        return jdbc.queryForObject("SELECT id, name, latitude, longitude, service_minutes FROM station WHERE id = ?",
                (rs, i) -> new PointRow(rs.getInt("id"), rs.getString("name"), rs.getDouble("latitude"),
                        rs.getDouble("longitude"), rs.getInt("service_minutes")), stationId);
    }

    public TruckRow findTruck(int truckId) {
        return jdbc.queryForObject("""
                SELECT t.id, t.reg_number, p.has_pump, p.has_meter
                FROM truck t JOIN truck_parameters p ON p.truck_id = t.id WHERE t.id = ?""",
                (rs, i) -> new TruckRow(rs.getInt("id"), rs.getString("reg_number"), rs.getBoolean("has_pump"),
                        rs.getBoolean("has_meter")), truckId);
    }

    public List<CompartmentRow> findCompartments(int truckId) {
        return jdbc.query("SELECT id, number, capacity FROM compartment WHERE truck_id = ? ORDER BY number",
                (rs, i) -> new CompartmentRow(rs.getInt("id"), rs.getInt("number"), rs.getDouble("capacity")),
                truckId);
    }

    public List<Integer> findCompartmentProducts(int compartmentId) {
        return jdbc.queryForList("SELECT product_id FROM compartment_product WHERE compartment_id = ?",
                Integer.class, compartmentId);
    }

    /** Интервалы объёма загрузки отсека (правила с purpose = 'loading'). */
    public List<VolumeRange> findLoadingRanges(int compartmentId) {
        return jdbc.query("""
                SELECT min_volume, max_volume FROM compartment_fill_rule
                WHERE compartment_id = ? AND purpose = 'loading'""",
                (rs, i) -> new VolumeRange(rs.getDouble(1), rs.getDouble(2)), compartmentId);
    }

    /** Активные водители без пересекающихся рейсов в интервале. */
    public List<Integer> findFreeDrivers(OffsetDateTime from, OffsetDateTime to) {
        return jdbc.queryForList("""
                SELECT u.id FROM app_user u JOIN app_role r ON r.id = u.role_id
                WHERE r.name = 'driver' AND u.is_active
                  AND NOT EXISTS (SELECT 1 FROM trip t WHERE t.driver_id = u.id AND t.status <> 'cancelled'
                                  AND t.planned_start < ? AND t.planned_end > ?)
                ORDER BY u.id""", Integer.class, to, from);
    }

    // ---------- запись черновика рейса ----------

    public int insertDraftTrip(int truckId, int driverId, int depotId, OffsetDateTime start, OffsetDateTime end) {
        return jdbc.queryForObject("""
                INSERT INTO trip (truck_id, driver_id, depot_id, status, planned_start, planned_end)
                VALUES (?, ?, ?, 'draft', ?, ?) RETURNING id""", Integer.class,
                truckId, driverId, depotId, start, end);
    }

    public int insertStop(int tripId, int stationId, int seqNo, OffsetDateTime plannedArrival) {
        return jdbc.queryForObject("""
                INSERT INTO trip_stop (trip_id, station_id, seq_no, planned_arrival)
                VALUES (?, ?, ?, ?) RETURNING id""", Integer.class, tripId, stationId, seqNo, plannedArrival);
    }

    public int insertLoad(int tripId, int compartmentId, int productId, String dischargeMode, double volume) {
        return jdbc.queryForObject("""
                INSERT INTO compartment_load (trip_id, compartment_id, product_id, discharge_mode, planned_volume)
                VALUES (?, ?, ?, ?::discharge_mode, ?) RETURNING id""", Integer.class,
                tripId, compartmentId, productId, dischargeMode, volume);
    }

    public void insertDelivery(int stopId, int requestLineId, int loadId, double volume) {
        jdbc.update("""
                INSERT INTO delivery (stop_id, request_line_id, compartment_load_id, planned_volume)
                VALUES (?, ?, ?, ?)""", stopId, requestLineId, loadId, volume);
    }
}
