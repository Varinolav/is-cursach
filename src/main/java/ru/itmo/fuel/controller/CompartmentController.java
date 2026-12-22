package ru.itmo.fuel.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import ru.itmo.fuel.dto.CompartmentDto;
import ru.itmo.fuel.service.CatalogService;

import java.util.List;

@RestController
@RequestMapping("/api/compartments")
@RequiredArgsConstructor
public class CompartmentController {
    private final CatalogService catalog;

    @GetMapping
    public List<CompartmentDto> list() {
        return catalog.compartments();
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public CompartmentDto create(@RequestBody CompartmentDto dto) {
        return catalog.saveCompartment(null, dto);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public CompartmentDto update(@PathVariable int id, @RequestBody CompartmentDto dto) {
        return catalog.saveCompartment(id, dto);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public void delete(@PathVariable int id) {
        catalog.deleteCompartment(id);
    }
}
