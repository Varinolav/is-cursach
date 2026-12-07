package ru.itmo.fuel.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

/** Технические параметры бензовоза. */
@Getter
@Setter
@Entity
@Table(name = "truck_parameters")
public class TruckParameters {
    @Id
    private Integer truckId;
    private BigDecimal curbMass;
    private BigDecimal maxGrossMass;
    private Boolean hasPump;
    private Boolean hasMeter;
}
