package ru.itmo.fuel.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import ru.itmo.fuel.entity.Depot;
import ru.itmo.fuel.repository.DepotRepository;

@RestController
@RequestMapping("/api/depots")
@RequiredArgsConstructor
public class DepotController extends CrudController<Depot> {
    private final DepotRepository repository;

    @Override
    protected JpaRepository<Depot, Integer> repository() {
        return repository;
    }
}
