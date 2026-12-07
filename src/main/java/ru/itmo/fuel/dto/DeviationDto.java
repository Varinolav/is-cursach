package ru.itmo.fuel.dto;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/** Отклонение с данными рейса и поставки. */
public record DeviationDto(Integer id, Integer tripId, Integer deliveryId, String type, String description,
                           String status, String decision, String result, OffsetDateTime registeredAt,
                           OffsetDateTime decidedAt, OffsetDateTime closedAt, String tripStatus,
                           String regNumber, BigDecimal deliveryPlanned, String stationName) {
}
