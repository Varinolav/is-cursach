package ru.itmo.fuel.dto;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

/** Карточка рейса: машина, план загрузки, остановки с поставками, отклонения, проверка плана, история. */
public record TripDetailsDto(Integer id, String status, OffsetDateTime plannedStart, OffsetDateTime plannedEnd,
                             OffsetDateTime actualStart, OffsetDateTime actualEnd, String residualAction,
                             Integer truckId, String regNumber, Boolean hasPump, Boolean hasMeter,
                             BigDecimal curbMass, BigDecimal maxGrossMass,
                             Integer driverId, String driverName, Integer depotId, String depotName,
                             List<CompartmentLoadDto> loads, List<TripStopDto> stops,
                             List<DeviationDto> deviations, List<PlanViolationDto> violations,
                             List<HistoryDto> history) {
}
