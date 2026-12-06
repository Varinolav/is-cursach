package ru.itmo.fuel.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import ru.itmo.fuel.entity.Station;
import ru.itmo.fuel.repository.StationRepository;

@RestController
@RequestMapping("/api/stations")
@RequiredArgsConstructor
public class StationController extends CrudController<Station> {
    private final StationRepository repository;

    @Override
    protected JpaRepository<Station, Integer> repository() {
        return repository;
    }
}
