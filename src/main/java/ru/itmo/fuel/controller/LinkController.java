package ru.itmo.fuel.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import ru.itmo.fuel.entity.CompartmentAxleLoad;
import ru.itmo.fuel.entity.CompartmentProduct;
import ru.itmo.fuel.entity.DepotProduct;
import ru.itmo.fuel.repository.CompartmentAxleLoadRepository;
import ru.itmo.fuel.repository.CompartmentProductRepository;
import ru.itmo.fuel.repository.DepotProductRepository;

import java.util.List;

/**
 * Связи «многие-ко-многим»: запас продуктов на нефтебазах, разрешённые продукты отсеков,
 * доли нагрузки отсеков на группы осей. Изменение — только администратор (FR-03).
 */
@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class LinkController {
    private final DepotProductRepository depotProducts;
    private final CompartmentProductRepository compartmentProducts;
    private final CompartmentAxleLoadRepository axleLoads;

    @GetMapping("/depot-products")
    public List<DepotProduct> depotProducts() {
        return depotProducts.findAll();
    }

    @PostMapping("/depot-products")
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public DepotProduct saveDepotProduct(@RequestBody DepotProduct e) {
        return depotProducts.saveAndFlush(e);
    }

    @DeleteMapping("/depot-products")
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public void deleteDepotProduct(@RequestParam Integer depotId, @RequestParam Integer productId) {
        DepotProduct.Key key = new DepotProduct.Key();
        key.setDepotId(depotId);
        key.setProductId(productId);
        depotProducts.deleteById(key);
    }

    @GetMapping("/compartment-products")
    public List<CompartmentProduct> compartmentProducts() {
        return compartmentProducts.findAll();
    }

    @PostMapping("/compartment-products")
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public CompartmentProduct saveCompartmentProduct(@RequestBody CompartmentProduct e) {
        return compartmentProducts.saveAndFlush(e);
    }

    @DeleteMapping("/compartment-products")
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public void deleteCompartmentProduct(@RequestParam Integer compartmentId, @RequestParam Integer productId) {
        CompartmentProduct.Key key = new CompartmentProduct.Key();
        key.setCompartmentId(compartmentId);
        key.setProductId(productId);
        compartmentProducts.deleteById(key);
    }

    @GetMapping("/axle-loads")
    public List<CompartmentAxleLoad> axleLoads() {
        return axleLoads.findAll();
    }

    @PostMapping("/axle-loads")
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public CompartmentAxleLoad saveAxleLoad(@RequestBody CompartmentAxleLoad e) {
        return axleLoads.saveAndFlush(e);
    }

    @DeleteMapping("/axle-loads")
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public void deleteAxleLoad(@RequestParam Integer compartmentId, @RequestParam Integer axleGroupId) {
        CompartmentAxleLoad.Key key = new CompartmentAxleLoad.Key();
        key.setCompartmentId(compartmentId);
        key.setAxleGroupId(axleGroupId);
        axleLoads.deleteById(key);
    }
}
