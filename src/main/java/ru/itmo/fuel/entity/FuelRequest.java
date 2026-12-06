package ru.itmo.fuel.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/** Заявка АЗС. */
@Getter
@Setter
@Entity
@Table(name = "fuel_request")
public class FuelRequest {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    private Integer stationId;
    private String status = "draft";
    private OffsetDateTime createdAt = OffsetDateTime.now();
    private OffsetDateTime submittedAt;
    private String comment;
}
