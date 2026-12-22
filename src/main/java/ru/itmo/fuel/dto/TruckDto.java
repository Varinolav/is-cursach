package ru.itmo.fuel.dto;

import java.math.BigDecimal;

public record TruckDto(Integer id, String regNumber, Boolean available, BigDecimal curbMass, BigDecimal maxGrossMass,
                       Boolean hasPump, Boolean hasMeter, BigDecimal totalCapacity) {
}
