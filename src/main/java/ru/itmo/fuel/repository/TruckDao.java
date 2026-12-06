package ru.itmo.fuel.repository;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

/** Уровень хранения бензовозов: сводный список и функция available_trucks этапа 2. */
@Repository
@RequiredArgsConstructor
public class TruckDao {
    private final JdbcTemplate jdbc;

    /** Бензовозы с параметрами и суммарной вместимостью отсеков. */
    public List<Map<String, Object>> findAllWithParameters() {
        return jdbc.queryForList("""
                SELECT t.id, t.reg_number, t.is_available AS available, p.curb_mass, p.max_gross_mass,
                       p.has_pump, p.has_meter,
                       (SELECT coalesce(sum(capacity), 0) FROM compartment c WHERE c.truck_id = t.id)
                           AS total_capacity
                FROM truck t JOIN truck_parameters p ON p.truck_id = t.id
                ORDER BY t.id""");
    }

    /** Бензовозы, свободные в интервале времени: функция available_trucks (FR-16). */
    public List<Map<String, Object>> availableTrucks(OffsetDateTime from, OffsetDateTime to) {
        return jdbc.queryForList("SELECT * FROM available_trucks(?, ?)", from, to);
    }
}
