package ru.itmo.fuel.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.DynamicInsert;

import java.time.OffsetDateTime;

/** Рейс бензовоза. Состояние рейса меняют бизнес-операции и процедуры БД этапа 2. */
@Getter
@Setter
@Entity
@Table(name = "trip")
@DynamicInsert // незаполненные поля не попадают в INSERT — действуют значения по умолчанию из БД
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
