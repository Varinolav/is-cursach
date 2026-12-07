package ru.itmo.fuel.dto;

import java.math.BigDecimal;
import java.util.List;

/** Отсек цистерны: разрешённые продукты и доли нагрузки на группы осей. */
public record CompartmentDto(Integer id, Integer truckId, Integer number, BigDecimal capacity, List<Integer> productIds,
                             List<AxleLoadDto> axleLoads) {
}
