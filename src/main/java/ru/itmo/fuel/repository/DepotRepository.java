package ru.itmo.fuel.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import ru.itmo.fuel.entity.Depot;

public interface DepotRepository extends JpaRepository<Depot, Integer> {
}
