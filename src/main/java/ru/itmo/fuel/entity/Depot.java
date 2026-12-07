package ru.itmo.fuel.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;

/** Нефтебаза. */
@Getter
@Setter
@Entity
@Table(name = "depot")
public class Depot {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    private String name;
    private String address;
    private BigDecimal latitude;
    private BigDecimal longitude;

    /** Запас продуктов на нефтебазе (таблица depot_product): код продукта → доступный объём, л. */
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "depot_product", joinColumns = @JoinColumn(name = "depot_id"))
    @MapKeyColumn(name = "product_id")
    @Column(name = "available_volume")
    private Map<Integer, BigDecimal> stock = new HashMap<>();
}
