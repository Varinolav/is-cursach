package ru.itmo.fuel.dto;

import java.math.BigDecimal;
import java.util.List;

public record CompartmentDto(Integer id, Integer truckId, Integer number, BigDecimal capacity, List<Integer> productIds,
                             List<AxleLoadDto> axleLoads) {
}
