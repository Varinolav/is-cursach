package ru.itmo.fuel.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

/** Ось или группа осей бензовоза. */
@Getter
@Setter
@Entity
@Table(name = "axle_group")
public class AxleGroup {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    private Integer truckId;
    private String name;
    private BigDecimal emptyLoad;
    private BigDecimal maxLoad;
}
