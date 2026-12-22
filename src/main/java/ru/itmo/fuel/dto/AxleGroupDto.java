package ru.itmo.fuel.dto;

import java.math.BigDecimal;

public record AxleGroupDto(Integer id, Integer truckId, String name, BigDecimal emptyLoad, BigDecimal maxLoad) {
}
