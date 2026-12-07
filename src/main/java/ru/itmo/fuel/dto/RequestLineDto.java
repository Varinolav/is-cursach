package ru.itmo.fuel.dto;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/** Строка заявки: принятый объём и объём в работе. */
public record RequestLineDto(Integer id, Integer tankId, Integer tankNumber, String productName, BigDecimal tankAvailable,
                             BigDecimal minVolume, BigDecimal maxVolume, BigDecimal preferredVolume,
                             OffsetDateTime windowStart, OffsetDateTime windowEnd, Boolean needsPump,
                             BigDecimal acceptedTotal, BigDecimal inWorkTotal) {
}
