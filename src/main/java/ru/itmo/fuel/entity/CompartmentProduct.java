package ru.itmo.fuel.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/** Продукт, разрешённый для отсека. */
@Getter
@Setter
@Entity
@Table(name = "compartment_product")
@IdClass(CompartmentProduct.Key.class)
public class CompartmentProduct {
    @Id
    private Integer compartmentId;
    @Id
    private Integer productId;

    @Getter
    @Setter
    public static class Key implements java.io.Serializable {
        private Integer compartmentId;
        private Integer productId;

        @Override
        public boolean equals(Object o) {
            return o instanceof Key k && java.util.Objects.equals(compartmentId, k.compartmentId)
                    && java.util.Objects.equals(productId, k.productId);
        }

        @Override
        public int hashCode() {
            return java.util.Objects.hash(compartmentId, productId);
        }
    }
}
