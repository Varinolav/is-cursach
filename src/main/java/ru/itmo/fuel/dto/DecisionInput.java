package ru.itmo.fuel.dto;

import java.math.BigDecimal;

/** Решение диспетчера по отклонению; volume — для частичного слива. */
public record DecisionInput(String decision, BigDecimal volume) {
}
