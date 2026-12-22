package ru.itmo.fuel.dto;

import java.math.BigDecimal;

public record ProductDto(Integer id, String name, BigDecimal density) {
}
