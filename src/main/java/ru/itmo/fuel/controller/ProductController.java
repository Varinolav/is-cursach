package ru.itmo.fuel.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import ru.itmo.fuel.dto.ProductDto;
import ru.itmo.fuel.service.CatalogService;

import java.util.List;

/** Виды нефтепродуктов. Просмотр — всем вошедшим пользователям, изменение — администратору (FR-03). */
@RestController
@RequestMapping("/api/products")
@RequiredArgsConstructor
public class ProductController {
    private final CatalogService catalog;

    @GetMapping
    public List<ProductDto> list() {
        return catalog.products();
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ProductDto create(@RequestBody ProductDto dto) {
        return catalog.saveProduct(null, dto);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ProductDto update(@PathVariable int id, @RequestBody ProductDto dto) {
        return catalog.saveProduct(id, dto);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public void delete(@PathVariable int id) {
        catalog.deleteProduct(id);
    }
}
