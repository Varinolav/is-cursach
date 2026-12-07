package ru.itmo.fuel.dto;

import java.math.BigDecimal;

/** Допустимый интервал объёма в отсеке при загрузке (loading) или в пути (transit). */
public record FillRuleDto(Integer id, Integer compartmentId, String purpose, BigDecimal minVolume, BigDecimal maxVolume) {
}
