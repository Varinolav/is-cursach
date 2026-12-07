package ru.itmo.fuel.dto;

import java.math.BigDecimal;

/** Загрузка отсека в рейсе. */
public record CompartmentLoadDto(Integer id, Integer compartmentId, Integer compartmentNumber, BigDecimal capacity,
                                 Integer productId, String productName, String dischargeMode,
                                 BigDecimal plannedVolume, BigDecimal actualVolume, BigDecimal currentVolume) {
}
