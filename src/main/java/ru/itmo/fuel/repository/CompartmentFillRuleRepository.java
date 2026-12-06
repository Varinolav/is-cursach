package ru.itmo.fuel.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import ru.itmo.fuel.entity.CompartmentFillRule;

public interface CompartmentFillRuleRepository extends JpaRepository<CompartmentFillRule, Integer> {
}
