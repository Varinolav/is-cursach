package ru.itmo.fuel.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.DynamicInsert;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/** Поставка по строке заявки из отсека рейса на остановке. */
@Getter
@Setter
@Entity
@Table(name = "delivery")
@DynamicInsert
public class Delivery {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    private Integer stopId;
    private Integer requestLineId;
    private Integer compartmentLoadId;
    private String status;
    private BigDecimal plannedVolume;
    private BigDecimal dispensedVolume;
    private BigDecimal acceptedVolume;
    private OffsetDateTime startedAt;
    private OffsetDateTime finishedAt;
    private OffsetDateTime postedAt;
}
