package ru.itmo.fuel.dto;

import java.time.OffsetDateTime;

public record HistoryDto(OffsetDateTime performedAt, String action, String userName, String status) {
}
