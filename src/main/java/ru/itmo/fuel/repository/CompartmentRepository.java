package ru.itmo.fuel.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import ru.itmo.fuel.entity.Compartment;

public interface CompartmentRepository extends JpaRepository<Compartment, Integer> {
}
