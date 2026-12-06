package ru.itmo.fuel.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import ru.itmo.fuel.entity.FuelRequest;

public interface FuelRequestRepository extends JpaRepository<FuelRequest, Integer> {
}
