package ru.itmo.fuel.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import ru.itmo.fuel.dto.StationDto;
import ru.itmo.fuel.service.CatalogService;

import java.util.List;

/** АЗС. Просмотр — всем вошедшим пользователям, изменение — администратору (FR-03). */
@RestController
@RequestMapping("/api/stations")
@RequiredArgsConstructor
public class StationController {
    private final CatalogService catalog;

    @GetMapping
    public List<StationDto> list() {
        return catalog.stations();
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public StationDto create(@RequestBody StationDto dto) {
        return catalog.saveStation(null, dto);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public StationDto update(@PathVariable int id, @RequestBody StationDto dto) {
        return catalog.saveStation(id, dto);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public void delete(@PathVariable int id) {
        catalog.deleteStation(id);
    }
}
