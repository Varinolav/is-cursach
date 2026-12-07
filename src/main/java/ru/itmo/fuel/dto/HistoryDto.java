package ru.itmo.fuel.dto;

import java.time.OffsetDateTime;

/** Запись журнала операций (FR-32). */
public record HistoryDto(OffsetDateTime performedAt, String action, String userName, String status) {
}
