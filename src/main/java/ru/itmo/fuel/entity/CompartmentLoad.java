package ru.itmo.fuel.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.DynamicInsert;

import java.math.BigDecimal;

/** Загрузка отсека в рейсе: продукт, режим слива, плановый, фактический и текущий объём. */
@Getter
@Setter
@Entity
@Table(name = "compartment_load")
@DynamicInsert
public class CompartmentLoad {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    private Integer tripId;
    private Integer compartmentId;
    private Integer productId;
    private String dischargeMode;
    private BigDecimal plannedVolume;
    private BigDecimal actualVolume;
    private BigDecimal currentVolume;
}
