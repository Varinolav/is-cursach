package ru.itmo.fuel.dto;

import java.util.List;

public record PreviewDto(boolean allowed, String message, List<PreviewDeliveryDto> deliveries) {
}
