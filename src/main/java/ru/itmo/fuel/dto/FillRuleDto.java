package ru.itmo.fuel.dto;

import java.math.BigDecimal;

public record FillRuleDto(Integer id, Integer compartmentId, String purpose, BigDecimal minVolume, BigDecimal maxVolume) {
}
