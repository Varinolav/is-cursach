package ru.itmo.fuel.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

/** Бензовоз. */
@Getter
@Setter
@Entity
@Table(name = "truck")
public class Truck {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    private String regNumber;
    @Column(name = "is_available")
    private Boolean available = true;
}
