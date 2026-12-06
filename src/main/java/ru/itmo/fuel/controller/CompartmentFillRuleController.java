package ru.itmo.fuel.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import ru.itmo.fuel.entity.CompartmentFillRule;
import ru.itmo.fuel.repository.CompartmentFillRuleRepository;

@RestController
@RequestMapping("/api/fill-rules")
@RequiredArgsConstructor
public class CompartmentFillRuleController extends CrudController<CompartmentFillRule> {
    private final CompartmentFillRuleRepository repository;

    @Override
    protected JpaRepository<CompartmentFillRule, Integer> repository() {
        return repository;
    }
}
