package ru.itmo.fuel.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import ru.itmo.fuel.entity.DepotProduct;

import java.math.BigDecimal;
import java.util.Optional;

/** Запасы продуктов на нефтебазах. */
public interface DepotProductRepository extends JpaRepository<DepotProduct, DepotProduct.Key> {

    Optional<DepotProduct> findByDepotIdAndProductId(Integer depotId, Integer productId);

    /** Списание загруженного топлива; 0 — запаса не хватает. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = """
            UPDATE depot_product SET available_volume = available_volume - :volume
            WHERE depot_id = :depotId AND product_id = :productId AND available_volume >= :volume""",
            nativeQuery = true)
    int take(int depotId, int productId, BigDecimal volume);
}
