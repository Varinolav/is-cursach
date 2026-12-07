package ru.itmo.fuel.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import ru.itmo.fuel.dto.MeasurementInput;
import ru.itmo.fuel.dto.TankDto;
import ru.itmo.fuel.security.CurrentUser;
import ru.itmo.fuel.service.TankService;

import java.util.List;

/** Резервуары АЗС: справочник администратора и замер оператором АЗС (FR-07). */
@RestController
@RequestMapping("/api/tanks")
@RequiredArgsConstructor
public class TankController {
    private final TankService tanks;

    @GetMapping
    public List<TankDto> list() {
        return tanks.list();
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public TankDto create(@RequestBody TankDto dto) {
        return tanks.save(null, dto);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public TankDto update(@PathVariable int id, @RequestBody TankDto dto) {
        return tanks.save(id, dto);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public void delete(@PathVariable int id) {
        tanks.delete(id);
    }

    /** Оператор АЗС регистрирует текущий остаток и доступный объём приёма своего резервуара. */
    @PutMapping("/{id}/measurement")
    @PreAuthorize("hasRole('STATION_OPERATOR')")
    public TankDto measure(@AuthenticationPrincipal CurrentUser user, @PathVariable int id,
                           @RequestBody MeasurementInput dto) {
        return tanks.measure(user, id, dto);
    }
}
