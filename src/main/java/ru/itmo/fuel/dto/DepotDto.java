package ru.itmo.fuel.dto;

import java.math.BigDecimal;
import java.util.List;

public record DepotDto(Integer id, String name, String address, BigDecimal latitude, BigDecimal longitude,
                       List<DepotStockDto> stock) {
}
