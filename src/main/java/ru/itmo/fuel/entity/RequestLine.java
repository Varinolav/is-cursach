package ru.itmo.fuel.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/** Строка заявки: потребность по одному резервуару. */
@Getter
@Setter
@Entity
@Table(name = "request_line")
public class RequestLine {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    private Integer requestId;
    private Integer tankId;
    private BigDecimal minVolume;
    private BigDecimal maxVolume;
    private BigDecimal preferredVolume;
    private OffsetDateTime windowStart;
    private OffsetDateTime windowEnd;
    private Boolean needsPump = false;
}
