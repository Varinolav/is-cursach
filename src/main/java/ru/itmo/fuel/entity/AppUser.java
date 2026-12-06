package ru.itmo.fuel.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/** Учётная запись пользователя. */
@Getter
@Setter
@Entity
@Table(name = "app_user")
public class AppUser {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    private String login;
    private String passwordHash;
    private String fullName;
    private Integer roleId;
    private Integer stationId;
    private Integer depotId;
    @Column(name = "is_active")
    private Boolean active = true;
}
