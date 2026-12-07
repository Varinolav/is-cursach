package ru.itmo.fuel.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.DynamicInsert;

import java.time.OffsetDateTime;

/** Отклонение от плана рейса и решение диспетчера по нему. */
@Getter
@Setter
@Entity
@Table(name = "deviation")
@DynamicInsert
public class Deviation {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    private Integer tripId;
    private Integer deliveryId;
    private String type;
    private String description;
    private String status;
    private String decision;
    private String result;
    private OffsetDateTime registeredAt;
    private OffsetDateTime decidedAt;
    private OffsetDateTime closedAt;
}
