package ru.itmo.fuel.dto;

import java.math.BigDecimal;

public record AxleLoadDto(Integer axleGroupId, BigDecimal loadShare) {
}
