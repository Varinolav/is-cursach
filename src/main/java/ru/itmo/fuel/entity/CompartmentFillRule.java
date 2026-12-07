package ru.itmo.fuel.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

/** Допустимое заполнение отсека (purpose: loading — при загрузке, transit — в пути). */
@Getter
@Setter
@Entity
@Table(name = "compartment_fill_rule")
public class CompartmentFillRule {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    private Integer compartmentId;
    private String purpose;
    private BigDecimal minVolume;
    private BigDecimal maxVolume;
}
