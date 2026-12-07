package ru.itmo.fuel.dto;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/** Поставка на остановке: отсек, резервуар, объёмы и состояние. */
public record DeliveryDto(Integer id, String status, BigDecimal plannedVolume, BigDecimal dispensedVolume,
                          BigDecimal acceptedVolume, OffsetDateTime startedAt, OffsetDateTime finishedAt,
                          OffsetDateTime postedAt, Integer requestId, Integer requestLineId,
                          Integer tankId, Integer tankNumber, BigDecimal tankAvailable, BigDecimal tankCurrent,
                          BigDecimal tankCapacity, Integer compartmentNumber, String productName,
                          String dischargeMode, Boolean needsPump) {
}
