package ru.itmo.fuel.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import ru.itmo.fuel.entity.AxleGroup;
import ru.itmo.fuel.repository.AxleGroupRepository;

@RestController
@RequestMapping("/api/axle-groups")
@RequiredArgsConstructor
public class AxleGroupController extends CrudController<AxleGroup> {
    private final AxleGroupRepository repository;

    @Override
    protected JpaRepository<AxleGroup, Integer> repository() {
        return repository;
    }
}
