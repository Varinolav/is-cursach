package ru.itmo.fuel.dto;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/** Резервуар АЗС. */
public record TankDto(Integer id, Integer stationId, Integer productId, Integer number, BigDecimal capacity,
                      BigDecimal currentVolume, BigDecimal availableVolume, OffsetDateTime measuredAt) {
}
