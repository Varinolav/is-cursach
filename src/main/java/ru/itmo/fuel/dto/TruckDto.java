package ru.itmo.fuel.dto;

import java.math.BigDecimal;

/** Бензовоз с параметрами; totalCapacity — суммарная вместимость отсеков (при сохранении не используется). */
public record TruckDto(Integer id, String regNumber, Boolean available, BigDecimal curbMass, BigDecimal maxGrossMass,
                       Boolean hasPump, Boolean hasMeter, BigDecimal totalCapacity) {
}
