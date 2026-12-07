package ru.itmo.fuel.dto;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/** Строка заявки: резервуар, интервал объёма, окно приёма, необходимость насоса. */
public record RequestLineInput(Integer tankId, BigDecimal minVolume, BigDecimal maxVolume, BigDecimal preferredVolume,
                               OffsetDateTime windowStart, OffsetDateTime windowEnd, Boolean needsPump) {
}
