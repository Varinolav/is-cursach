package ru.itmo.fuel.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import ru.itmo.fuel.entity.Tank;

import java.math.BigDecimal;

/** Резервуары АЗС. */
public interface TankRepository extends JpaRepository<Tank, Integer> {

    /** Оприходование принятого объёма: остаток растёт, доступный для приёма объём уменьшается. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = """
            UPDATE tank SET current_volume = least(current_volume + :volume, capacity),
                            available_volume = greatest(available_volume - :volume, 0),
                            measured_at = now()
            WHERE id = :tankId""", nativeQuery = true)
    void addAcceptedVolume(int tankId, BigDecimal volume);
}
