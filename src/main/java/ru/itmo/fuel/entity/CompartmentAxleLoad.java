package ru.itmo.fuel.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/** Доля нагрузки отсека на группу осей. */
@Getter
@Setter
@Entity
@Table(name = "compartment_axle_load")
@IdClass(CompartmentAxleLoad.Key.class)
public class CompartmentAxleLoad {
    @Id
    private Integer compartmentId;
    @Id
    private Integer axleGroupId;
    private BigDecimal loadShare;

    @Getter
    @Setter
    public static class Key implements java.io.Serializable {
        private Integer compartmentId;
        private Integer axleGroupId;

        @Override
        public boolean equals(Object o) {
            return o instanceof Key k && java.util.Objects.equals(compartmentId, k.compartmentId)
                    && java.util.Objects.equals(axleGroupId, k.axleGroupId);
        }

        @Override
        public int hashCode() {
            return java.util.Objects.hash(compartmentId, axleGroupId);
        }
    }
}
