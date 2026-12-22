package ru.itmo.fuel.dto;

import java.math.BigDecimal;

public record MeasurementInput(BigDecimal currentVolume, BigDecimal availableVolume) {
}
