package ru.itmo.fuel.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import ru.itmo.fuel.dto.AxleGroupDto;
import ru.itmo.fuel.service.CatalogService;

import java.util.List;

/** Оси и группы осей бензовозов. Просмотр — всем вошедшим пользователям, изменение — администратору (FR-03). */
@RestController
@RequestMapping("/api/axle-groups")
@RequiredArgsConstructor
public class AxleGroupController {
    private final CatalogService catalog;

    @GetMapping
    public List<AxleGroupDto> list() {
        return catalog.axleGroups();
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public AxleGroupDto create(@RequestBody AxleGroupDto dto) {
        return catalog.saveAxleGroup(null, dto);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public AxleGroupDto update(@PathVariable int id, @RequestBody AxleGroupDto dto) {
        return catalog.saveAxleGroup(id, dto);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public void delete(@PathVariable int id) {
        catalog.deleteAxleGroup(id);
    }
}
