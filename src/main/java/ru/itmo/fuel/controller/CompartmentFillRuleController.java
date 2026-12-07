package ru.itmo.fuel.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import ru.itmo.fuel.dto.FillRuleDto;
import ru.itmo.fuel.service.CatalogService;

import java.util.List;

/** Правила наполнения отсеков при загрузке и в пути. Просмотр — всем вошедшим пользователям, изменение — администратору (FR-03). */
@RestController
@RequestMapping("/api/fill-rules")
@RequiredArgsConstructor
public class CompartmentFillRuleController {
    private final CatalogService catalog;

    @GetMapping
    public List<FillRuleDto> list() {
        return catalog.fillRules();
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public FillRuleDto create(@RequestBody FillRuleDto dto) {
        return catalog.saveFillRule(null, dto);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public FillRuleDto update(@PathVariable int id, @RequestBody FillRuleDto dto) {
        return catalog.saveFillRule(id, dto);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public void delete(@PathVariable int id) {
        catalog.deleteFillRule(id);
    }
}
