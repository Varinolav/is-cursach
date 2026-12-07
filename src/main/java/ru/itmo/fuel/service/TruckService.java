package ru.itmo.fuel.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.itmo.fuel.dto.AvailableTruckDto;
import ru.itmo.fuel.dto.IdDto;
import ru.itmo.fuel.dto.TruckDto;
import ru.itmo.fuel.entity.Truck;
import ru.itmo.fuel.entity.TruckParameters;
import ru.itmo.fuel.repository.TruckParametersRepository;
import ru.itmo.fuel.repository.TruckRepository;

import java.time.OffsetDateTime;
import java.util.List;

/** Бензовозы и их параметры: машина и параметры сохраняются в одной транзакции. */
@Service
@RequiredArgsConstructor
public class TruckService {
    private final TruckRepository trucks;
    private final TruckParametersRepository parameters;

    public List<TruckDto> list() {
        return trucks.findAllDtos();
    }

    /** Бензовозы, свободные в интервале времени (функция available_trucks, FR-16). */
    public List<AvailableTruckDto> available(OffsetDateTime from, OffsetDateTime to) {
        return trucks.findAvailable(from, to);
    }

    @Transactional
    public IdDto save(Integer id, TruckDto dto) {
        Truck truck = id == null ? new Truck()
                : trucks.findById(id).orElseThrow(() -> BusinessException.notFound("Бензовоз"));
        truck.setRegNumber(dto.regNumber());
        truck.setAvailable(dto.available() == null || dto.available());
        truck = trucks.saveAndFlush(truck);
        TruckParameters p = parameters.findById(truck.getId()).orElseGet(TruckParameters::new);
        p.setTruckId(truck.getId());
        p.setCurbMass(dto.curbMass());
        p.setMaxGrossMass(dto.maxGrossMass());
        p.setHasPump(Boolean.TRUE.equals(dto.hasPump()));
        p.setHasMeter(Boolean.TRUE.equals(dto.hasMeter()));
        parameters.saveAndFlush(p);
        return new IdDto(truck.getId());
    }

    @Transactional
    public void delete(int id) {
        trucks.deleteById(id);
        trucks.flush();
    }
}
