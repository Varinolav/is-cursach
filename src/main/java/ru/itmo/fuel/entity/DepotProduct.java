package ru.itmo.fuel.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/** Запас продукта на нефтебазе. */
@Getter
@Setter
@Entity
@Table(name = "depot_product")
@IdClass(DepotProduct.Key.class)
public class DepotProduct {
    @Id
    private Integer depotId;
    @Id
    private Integer productId;
    private BigDecimal availableVolume;

    @Getter
    @Setter
    public static class Key implements java.io.Serializable {
        private Integer depotId;
        private Integer productId;

        @Override
        public boolean equals(Object o) {
            return o instanceof Key k && java.util.Objects.equals(depotId, k.depotId)
                    && java.util.Objects.equals(productId, k.productId);
        }

        @Override
        public int hashCode() {
            return java.util.Objects.hash(depotId, productId);
        }
    }
}
