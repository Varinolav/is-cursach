package ru.itmo.fuel.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import ru.itmo.fuel.dto.AvailableTruckDto;
import ru.itmo.fuel.dto.IdDto;
import ru.itmo.fuel.dto.TruckDto;
import ru.itmo.fuel.service.TruckService;

import java.time.OffsetDateTime;
import java.util.List;

@RestController
@RequestMapping("/api/trucks")
@RequiredArgsConstructor
public class TruckController {
    private final TruckService trucks;

    @GetMapping
    public List<TruckDto> list() {
        return trucks.list();
    }

    @GetMapping("/available")
    public List<AvailableTruckDto> available(@RequestParam OffsetDateTime from, @RequestParam OffsetDateTime to) {
        return trucks.available(from, to);
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public IdDto create(@RequestBody TruckDto dto) {
        return trucks.save(null, dto);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public IdDto update(@PathVariable int id, @RequestBody TruckDto dto) {
        return trucks.save(id, dto);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public void delete(@PathVariable int id) {
        trucks.delete(id);
    }
}
