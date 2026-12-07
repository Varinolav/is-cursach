package ru.itmo.fuel.service;

import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.itmo.fuel.dto.MeasurementInput;
import ru.itmo.fuel.dto.TankDto;
import ru.itmo.fuel.entity.Tank;
import ru.itmo.fuel.repository.TankRepository;
import ru.itmo.fuel.security.CurrentUser;

import java.time.OffsetDateTime;
import java.util.List;

/** Резервуары АЗС: справочник администратора и регистрация замера оператором АЗС (FR-07). */
@Service
@RequiredArgsConstructor
public class TankService {
    private final TankRepository tanks;

    public List<TankDto> list() {
        return tanks.findAll(Sort.by("id")).stream().map(TankService::toDto).toList();
    }

    @Transactional
    public TankDto save(Integer id, TankDto dto) {
        Tank t = id == null ? new Tank() : load(id);
        t.setStationId(dto.stationId());
        t.setProductId(dto.productId());
        t.setNumber(dto.number());
        t.setCapacity(dto.capacity());
        t.setCurrentVolume(dto.currentVolume());
        t.setAvailableVolume(dto.availableVolume());
        t.setMeasuredAt(dto.measuredAt() == null ? OffsetDateTime.now() : dto.measuredAt());
        return toDto(tanks.saveAndFlush(t));
    }

    @Transactional
    public void delete(int id) {
        tanks.deleteById(id);
        tanks.flush();
    }

    /** Оператор АЗС регистрирует текущий остаток и доступный объём приёма своего резервуара. */
    @Transactional
    public TankDto measure(CurrentUser user, int id, MeasurementInput m) {
        Tank tank = load(id);
        if (!tank.getStationId().equals(user.stationId())) {
            throw BusinessException.forbidden();
        }
        if (m.currentVolume() == null || m.availableVolume() == null) {
            throw new BusinessException("Укажите текущий остаток и доступный объём");
        }
        if (m.currentVolume().add(m.availableVolume()).compareTo(tank.getCapacity()) > 0) {
            throw new BusinessException("Остаток и доступный объём вместе превышают вместимость резервуара ("
                    + tank.getCapacity() + " л)");
        }
        tank.setCurrentVolume(m.currentVolume());
        tank.setAvailableVolume(m.availableVolume());
        tank.setMeasuredAt(OffsetDateTime.now());
        return toDto(tanks.saveAndFlush(tank));
    }

    private Tank load(int id) {
        return tanks.findById(id).orElseThrow(() -> BusinessException.notFound("Резервуар"));
    }

    private static TankDto toDto(Tank t) {
        return new TankDto(t.getId(), t.getStationId(), t.getProductId(), t.getNumber(), t.getCapacity(),
                t.getCurrentVolume(), t.getAvailableVolume(), t.getMeasuredAt());
    }
}
