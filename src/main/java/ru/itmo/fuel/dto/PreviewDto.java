package ru.itmo.fuel.dto;

import java.util.List;

/** Пересчёт оставшейся части рейса для решения по отклонению (FR-28). */
public record PreviewDto(boolean allowed, String message, List<PreviewDeliveryDto> deliveries) {
}
