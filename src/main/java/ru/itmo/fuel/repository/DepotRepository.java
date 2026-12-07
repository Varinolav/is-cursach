package ru.itmo.fuel.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import ru.itmo.fuel.entity.Depot;

import java.math.BigDecimal;

/** Нефтебазы и запасы продуктов на них. */
public interface DepotRepository extends JpaRepository<Depot, Integer> {

    /** Списание загруженного топлива с запаса нефтебазы; 0 — запаса не хватает. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = """
            UPDATE depot_product SET available_volume = available_volume - :volume
            WHERE depot_id = :depotId AND product_id = :productId AND available_volume >= :volume""",
            nativeQuery = true)
    int takeStock(int depotId, int productId, BigDecimal volume);
}
