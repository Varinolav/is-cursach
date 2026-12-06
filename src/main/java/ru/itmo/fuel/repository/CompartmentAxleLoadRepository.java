package ru.itmo.fuel.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import ru.itmo.fuel.entity.CompartmentAxleLoad;

public interface CompartmentAxleLoadRepository extends JpaRepository<CompartmentAxleLoad, CompartmentAxleLoad.Key> {
}
