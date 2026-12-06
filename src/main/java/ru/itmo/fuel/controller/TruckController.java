package ru.itmo.fuel.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import ru.itmo.fuel.entity.Truck;
import ru.itmo.fuel.entity.TruckParameters;
import ru.itmo.fuel.repository.TruckParametersRepository;
import ru.itmo.fuel.repository.TruckRepository;
import ru.itmo.fuel.service.BusinessException;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

/**
 * Бензовозы вместе с их параметрами (одна запись параметров на машину,
 * поэтому машина и параметры сохраняются в одной транзакции).
 */
@RestController
@RequestMapping("/api/trucks")
@RequiredArgsConstructor
public class TruckController {
    private final TruckRepository trucks;
    private final TruckParametersRepository parameters;
    private final JdbcTemplate jdbc;

    public record TruckDto(Integer id, String regNumber, Boolean available, BigDecimal curbMass,
                           BigDecimal maxGrossMass, Boolean hasPump, Boolean hasMeter) {
    }

    @GetMapping
    public List<Map<String, Object>> list() {
        return jdbc.queryForList("""
                SELECT t.id, t.reg_number, t.is_available AS available, p.curb_mass, p.max_gross_mass,
                       p.has_pump, p.has_meter,
                       (SELECT coalesce(sum(capacity), 0) FROM compartment c WHERE c.truck_id = t.id)
                           AS total_capacity
                FROM truck t JOIN truck_parameters p ON p.truck_id = t.id
                ORDER BY t.id""");
    }

    /** Бензовозы, свободные в интервале времени (функция available_trucks, FR-16). */
    @GetMapping("/available")
    public List<Map<String, Object>> available(@RequestParam OffsetDateTime from, @RequestParam OffsetDateTime to) {
        return jdbc.queryForList("SELECT * FROM available_trucks(?, ?)", from, to);
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public Map<String, Object> create(@RequestBody TruckDto dto) {
        Truck truck = new Truck();
        return save(truck, dto);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public Map<String, Object> update(@PathVariable Integer id, @RequestBody TruckDto dto) {
        Truck truck = trucks.findById(id).orElseThrow(() -> BusinessException.notFound("Бензовоз"));
        return save(truck, dto);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public void delete(@PathVariable Integer id) {
        trucks.deleteById(id);
        trucks.flush();
    }

    private Map<String, Object> save(Truck truck, TruckDto dto) {
        truck.setRegNumber(dto.regNumber());
        truck.setAvailable(dto.available() == null || dto.available());
        truck = trucks.saveAndFlush(truck);
        TruckParameters p = parameters.findById(truck.getId()).orElseGet(TruckParameters::new);
        p.setTruckId(truck.getId());
        p.setCurbMass(dto.curbMass());
        p.setMaxGrossMass(dto.maxGrossMass());
        p.setHasPump(Boolean.TRUE.equals(dto.hasPump()));
        p.setHasMeter(Boolean.TRUE.equals(dto.hasMeter()));
        parameters.saveAndFlush(p);
        return Map.of("id", truck.getId());
    }
}
