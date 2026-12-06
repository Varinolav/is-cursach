package ru.itmo.fuel.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/** Отсек цистерны. */
@Getter
@Setter
@Entity
@Table(name = "compartment")
public class Compartment implements Identified {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    private Integer truckId;
    private Integer number;
    private BigDecimal capacity;
}
