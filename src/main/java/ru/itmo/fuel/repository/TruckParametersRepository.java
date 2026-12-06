package ru.itmo.fuel.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import ru.itmo.fuel.entity.TruckParameters;

public interface TruckParametersRepository extends JpaRepository<TruckParameters, Integer> {
}
