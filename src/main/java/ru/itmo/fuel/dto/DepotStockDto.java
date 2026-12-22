package ru.itmo.fuel.dto;

import java.math.BigDecimal;

public record DepotStockDto(Integer productId, BigDecimal availableVolume) {
}
