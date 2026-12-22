package ru.itmo.fuel.dto;

import java.time.OffsetDateTime;

public record TripSummaryDto(Integer id, String status, OffsetDateTime plannedStart, OffsetDateTime plannedEnd,
                             OffsetDateTime actualStart, OffsetDateTime actualEnd, String residualAction,
                             String regNumber, String driverName, String depotName, String route,
                             Long openDeviations) {
}
