package ru.itmo.fuel.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import ru.itmo.fuel.entity.Tank;
import ru.itmo.fuel.repository.TankRepository;
import ru.itmo.fuel.security.CurrentUser;
import ru.itmo.fuel.service.BusinessException;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/** Резервуары АЗС: справочник администратора и регистрация замера оператором АЗС (FR-07). */
@RestController
@RequestMapping("/api/tanks")
@RequiredArgsConstructor
public class TankController extends CrudController<Tank> {
    private final TankRepository repository;

    @Override
    protected JpaRepository<Tank, Integer> repository() {
        return repository;
    }

    public record Measurement(BigDecimal currentVolume, BigDecimal availableVolume) {
    }

    /** Оператор АЗС регистрирует текущий остаток и доступный объём приёма своего резервуара. */
    @PutMapping("/{id}/measurement")
    @PreAuthorize("hasRole('STATION_OPERATOR')")
    @Transactional
    public Tank measure(@PathVariable Integer id, @RequestBody Measurement m,
                        @AuthenticationPrincipal CurrentUser user) {
        Tank tank = repository.findById(id).orElseThrow(() -> BusinessException.notFound("Резервуар"));
        if (!tank.getStationId().equals(user.stationId())) {
            throw BusinessException.forbidden();
        }
        if (m.currentVolume() == null || m.availableVolume() == null) {
            throw new BusinessException("Укажите текущий остаток и доступный объём");
        }
        if (m.currentVolume().add(m.availableVolume()).compareTo(tank.getCapacity()) > 0) {
            throw new BusinessException("Остаток и доступный объём вместе превышают вместимость резервуара ("
                    + tank.getCapacity() + " л)");
        }
        tank.setCurrentVolume(m.currentVolume());
        tank.setAvailableVolume(m.availableVolume());
        tank.setMeasuredAt(OffsetDateTime.now());
        return repository.saveAndFlush(tank);
    }
}
