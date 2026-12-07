package ru.itmo.fuel.dto;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/** Поставка по заявке. */
public record RequestDeliveryDto(Integer id, String status, BigDecimal plannedVolume, BigDecimal dispensedVolume,
                                 BigDecimal acceptedVolume, OffsetDateTime postedAt, Integer requestLineId,
                                 Integer tripId, String tripStatus) {
}
