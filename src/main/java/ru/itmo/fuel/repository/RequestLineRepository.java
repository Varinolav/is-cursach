package ru.itmo.fuel.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import ru.itmo.fuel.dto.RequestLineDto;
import ru.itmo.fuel.entity.RequestLine;

import java.util.List;

/** Строки заявок. */
public interface RequestLineRepository extends JpaRepository<RequestLine, Integer> {
    List<RequestLine> findByRequestIdOrderById(Integer requestId);

    void deleteByRequestId(Integer requestId);

    /** Строки заявки: принятый объём и объём в работе по каждой строке (FR-30). */
    @Query("""
            SELECT new ru.itmo.fuel.dto.RequestLineDto(l.id, l.tankId, t.number, p.name, t.availableVolume,
                   l.minVolume, l.maxVolume, l.preferredVolume, l.windowStart, l.windowEnd, l.needsPump,
                   (SELECT coalesce(sum(d.acceptedVolume), 0) FROM Delivery d
                    WHERE d.requestLineId = l.id AND d.postedAt IS NOT NULL),
                   (SELECT coalesce(sum(d.plannedVolume), 0) FROM Delivery d
                    WHERE d.requestLineId = l.id
                      AND d.status IN ('planned', 'arrived', 'admitted', 'discharging', 'measured')))
            FROM RequestLine l JOIN Tank t ON t.id = l.tankId JOIN Product p ON p.id = t.productId
            WHERE l.requestId = :requestId ORDER BY l.id""")
    List<RequestLineDto> findDtosByRequest(int requestId);
}
