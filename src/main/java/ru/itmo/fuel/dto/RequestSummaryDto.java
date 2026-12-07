package ru.itmo.fuel.dto;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/** Заявка в списке: итоги по строкам. */
public record RequestSummaryDto(Integer id, Integer stationId, String stationName, String status,
                                OffsetDateTime createdAt, OffsetDateTime submittedAt, String comment,
                                Long lineCount, BigDecimal totalMin, BigDecimal totalMax) {
}
