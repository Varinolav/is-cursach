package ru.itmo.fuel.dto;

import java.math.BigDecimal;

/** АЗС. */
public record StationDto(Integer id, String name, String address, BigDecimal latitude, BigDecimal longitude,
                         Integer serviceMinutes) {
}
