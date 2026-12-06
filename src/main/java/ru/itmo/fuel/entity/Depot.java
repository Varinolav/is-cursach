package ru.itmo.fuel.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/** Нефтебаза. */
@Getter
@Setter
@Entity
@Table(name = "depot")
public class Depot implements Identified {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    private String name;
    private String address;
    private BigDecimal latitude;
    private BigDecimal longitude;
}
