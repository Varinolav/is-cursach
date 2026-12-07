package ru.itmo.fuel.dto;

import java.math.BigDecimal;

/** Ось или группа осей бензовоза. */
public record AxleGroupDto(Integer id, Integer truckId, String name, BigDecimal emptyLoad, BigDecimal maxLoad) {
}
