package ru.itmo.fuel.dto;

import java.time.OffsetDateTime;
import java.util.List;

/** Карточка заявки: строки со степенью исполнения (FR-30), поставки, история (FR-32). */
public record RequestDetailsDto(Integer id, Integer stationId, String stationName, String status,
                                OffsetDateTime createdAt, OffsetDateTime submittedAt, String comment,
                                List<RequestLineDto> lines, List<RequestDeliveryDto> deliveries,
                                List<HistoryDto> history) {
}
