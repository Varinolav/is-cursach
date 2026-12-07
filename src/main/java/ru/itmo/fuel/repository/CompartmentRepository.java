package ru.itmo.fuel.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import ru.itmo.fuel.entity.Compartment;

import java.util.List;

public interface CompartmentRepository extends JpaRepository<Compartment, Integer> {
    List<Compartment> findByTruckIdOrderByNumber(Integer truckId);
}
