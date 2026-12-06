package ru.itmo.fuel.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import ru.itmo.fuel.entity.Truck;

public interface TruckRepository extends JpaRepository<Truck, Integer> {
}
