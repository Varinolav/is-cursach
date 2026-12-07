package ru.itmo.fuel.dto;

import java.math.BigDecimal;

/** Запас продукта на нефтебазе. */
public record DepotStockDto(Integer productId, BigDecimal availableVolume) {
}
