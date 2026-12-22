package ru.itmo.fuel.dto;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

public record RequestLineInput(Integer tankId, BigDecimal minVolume, BigDecimal maxVolume, BigDecimal preferredVolume,
                               OffsetDateTime windowStart, OffsetDateTime windowEnd, Boolean needsPump) {
}
