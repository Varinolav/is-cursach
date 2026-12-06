package ru.itmo.fuel.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import ru.itmo.fuel.entity.AxleGroup;

public interface AxleGroupRepository extends JpaRepository<AxleGroup, Integer> {
}
