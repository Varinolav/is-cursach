package ru.itmo.fuel.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import ru.itmo.fuel.entity.Station;

public interface StationRepository extends JpaRepository<Station, Integer> {
}
