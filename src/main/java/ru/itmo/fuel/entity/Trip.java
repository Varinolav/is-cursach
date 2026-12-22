package ru.itmo.fuel.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.DynamicInsert;

import java.time.OffsetDateTime;

@Getter
@Setter
@Entity
@Table(name = "trip")
@DynamicInsert
public class Trip {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    private Integer truckId;
    private Integer driverId;
    private Integer depotId;
    private String status;
    private OffsetDateTime plannedStart;
    private OffsetDateTime plannedEnd;
    private OffsetDateTime actualStart;
    private OffsetDateTime actualEnd;
    private String residualAction;
}
