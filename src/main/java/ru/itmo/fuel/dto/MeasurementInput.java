package ru.itmo.fuel.dto;

import java.math.BigDecimal;

/** Замер резервуара оператором АЗС (FR-07). */
public record MeasurementInput(BigDecimal currentVolume, BigDecimal availableVolume) {
}
