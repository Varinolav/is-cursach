package ru.itmo.fuel.dto;

import java.time.OffsetDateTime;
import java.util.List;

/** Остановка рейса на АЗС с поставками. */
public record TripStopDto(Integer id, Integer seqNo, Integer stationId, String stationName, String address,
                          OffsetDateTime plannedArrival, OffsetDateTime actualArrival,
                          List<DeliveryDto> deliveries) {
    /** Остановка без поставок — поставки добавляются методом {@link #withDeliveries}. */
    public TripStopDto(Integer id, Integer seqNo, Integer stationId, String stationName, String address,
                       OffsetDateTime plannedArrival, OffsetDateTime actualArrival) {
        this(id, seqNo, stationId, stationName, address, plannedArrival, actualArrival, List.of());
    }

    public TripStopDto withDeliveries(List<DeliveryDto> list) {
        return new TripStopDto(id, seqNo, stationId, stationName, address, plannedArrival, actualArrival, list);
    }
}
