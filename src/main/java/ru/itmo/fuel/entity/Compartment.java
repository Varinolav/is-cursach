package ru.itmo.fuel.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

@Getter
@Setter
@Entity
@Table(name = "compartment")
public class Compartment {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    private Integer truckId;
    private Integer number;
    private BigDecimal capacity;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "compartment_product", joinColumns = @JoinColumn(name = "compartment_id"))
    @Column(name = "product_id")
    private Set<Integer> productIds = new HashSet<>();

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "compartment_axle_load", joinColumns = @JoinColumn(name = "compartment_id"))
    @MapKeyColumn(name = "axle_group_id")
    @Column(name = "load_share")
    private Map<Integer, BigDecimal> axleLoadShares = new HashMap<>();
}
