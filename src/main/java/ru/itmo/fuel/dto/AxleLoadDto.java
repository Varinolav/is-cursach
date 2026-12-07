package ru.itmo.fuel.dto;

import java.math.BigDecimal;

/** Доля нагрузки отсека на группу осей. */
public record AxleLoadDto(Integer axleGroupId, BigDecimal loadShare) {
}
