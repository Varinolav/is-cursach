package ru.itmo.fuel.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import ru.itmo.fuel.entity.CompartmentFillRule;

import java.util.List;

public interface CompartmentFillRuleRepository extends JpaRepository<CompartmentFillRule, Integer> {
    List<CompartmentFillRule> findByCompartmentIdAndPurpose(Integer compartmentId, String purpose);
}
