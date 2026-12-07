package ru.itmo.fuel.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import ru.itmo.fuel.dto.DepotDto;
import ru.itmo.fuel.service.CatalogService;

import java.util.List;

/** Нефтебазы и запасы продуктов на них. Просмотр — всем вошедшим пользователям, изменение — администратору (FR-03). */
@RestController
@RequestMapping("/api/depots")
@RequiredArgsConstructor
public class DepotController {
    private final CatalogService catalog;

    @GetMapping
    public List<DepotDto> list() {
        return catalog.depots();
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public DepotDto create(@RequestBody DepotDto dto) {
        return catalog.saveDepot(null, dto);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public DepotDto update(@PathVariable int id, @RequestBody DepotDto dto) {
        return catalog.saveDepot(id, dto);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public void delete(@PathVariable int id) {
        catalog.deleteDepot(id);
    }
}
