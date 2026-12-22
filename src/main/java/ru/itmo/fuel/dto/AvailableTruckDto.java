package ru.itmo.fuel.dto;

import java.math.BigDecimal;

public record AvailableTruckDto(Integer truckId, String regNumber, BigDecimal totalCapacity, Boolean hasPump,
                                Boolean hasMeter) {
}
