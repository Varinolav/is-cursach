package ru.itmo.fuel.dto;

import java.math.BigDecimal;

public record PreviewDeliveryDto(Integer id, String status, BigDecimal plannedVolume, Integer seqNo, String stationName,
                                 Integer compartmentNumber) {
}
