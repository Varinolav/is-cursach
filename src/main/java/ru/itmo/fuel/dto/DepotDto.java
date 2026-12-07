package ru.itmo.fuel.dto;

import java.math.BigDecimal;
import java.util.List;

/** Нефтебаза и запас продуктов на ней. */
public record DepotDto(Integer id, String name, String address, BigDecimal latitude, BigDecimal longitude,
                       List<DepotStockDto> stock) {
}
