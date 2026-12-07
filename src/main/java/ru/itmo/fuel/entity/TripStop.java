package ru.itmo.fuel.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.DynamicInsert;

import java.time.OffsetDateTime;

/** Остановка рейса на АЗС. */
@Getter
@Setter
@Entity
@Table(name = "trip_stop")
@DynamicInsert
public class TripStop {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    private Integer tripId;
    private Integer stationId;
    private Integer seqNo;
    private OffsetDateTime plannedArrival;
    private OffsetDateTime actualArrival;
}
