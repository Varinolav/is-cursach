package ru.itmo.fuel.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import ru.itmo.fuel.entity.Compartment;
import ru.itmo.fuel.repository.CompartmentRepository;

@RestController
@RequestMapping("/api/compartments")
@RequiredArgsConstructor
public class CompartmentController extends CrudController<Compartment> {
    private final CompartmentRepository repository;

    @Override
    protected JpaRepository<Compartment, Integer> repository() {
        return repository;
    }
}
