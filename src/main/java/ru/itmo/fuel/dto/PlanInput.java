package ru.itmo.fuel.dto;

import java.time.OffsetDateTime;
import java.util.List;

/** Параметры планирования: заявки, нефтебаза, время начала; бензовоз и водитель — по желанию. */
public record PlanInput(List<Integer> requestIds, Integer depotId, OffsetDateTime start, Integer truckId,
                        Integer driverId) {
}
