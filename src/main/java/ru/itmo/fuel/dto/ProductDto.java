package ru.itmo.fuel.dto;

import java.math.BigDecimal;

/** Вид нефтепродукта. */
public record ProductDto(Integer id, String name, BigDecimal density) {
}
