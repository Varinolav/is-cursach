package ru.itmo.fuel.dto;

import java.math.BigDecimal;

/** Поставка рейса после применения решения. */
public record PreviewDeliveryDto(Integer id, String status, BigDecimal plannedVolume, Integer seqNo, String stationName,
                                 Integer compartmentNumber) {
}
