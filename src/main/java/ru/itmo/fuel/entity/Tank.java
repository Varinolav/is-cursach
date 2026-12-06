package ru.itmo.fuel.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/** Резервуар АЗС. */
@Getter
@Setter
@Entity
@Table(name = "tank")
public class Tank implements Identified {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    private Integer stationId;
    private Integer productId;
    private Integer number;
    private BigDecimal capacity;
    private BigDecimal currentVolume;
    private BigDecimal availableVolume;
    private OffsetDateTime measuredAt;
}
