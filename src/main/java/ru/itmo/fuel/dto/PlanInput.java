package ru.itmo.fuel.dto;

import java.time.OffsetDateTime;
import java.util.List;

public record PlanInput(List<Integer> requestIds, Integer depotId, OffsetDateTime start, Integer truckId,
                        Integer driverId) {
}
