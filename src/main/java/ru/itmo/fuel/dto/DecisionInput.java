package ru.itmo.fuel.dto;

import java.math.BigDecimal;

public record DecisionInput(String decision, BigDecimal volume) {
}
