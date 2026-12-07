package ru.itmo.fuel.dto;

import java.math.BigDecimal;

/** Бензовоз, свободный в интервале времени (функция available_trucks). */
public record AvailableTruckDto(Integer truckId, String regNumber, BigDecimal totalCapacity, Boolean hasPump,
                                Boolean hasMeter) {
}
