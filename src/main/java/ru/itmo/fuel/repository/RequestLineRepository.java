package ru.itmo.fuel.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import ru.itmo.fuel.entity.RequestLine;

import java.util.List;

public interface RequestLineRepository extends JpaRepository<RequestLine, Integer> {
    List<RequestLine> findByRequestIdOrderById(Integer requestId);

    void deleteByRequestId(Integer requestId);
}
