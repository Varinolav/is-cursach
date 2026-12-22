package ru.itmo.fuel.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import ru.itmo.fuel.entity.OperationLog;

import java.util.List;

public interface OperationLogRepository extends JpaRepository<OperationLog, Long> {

    @Query(value = "SELECT set_config('app.user_id', :userId, true)", nativeQuery = true)
    String setSessionUser(String userId);

    List<OperationLog> findByEntityTypeAndEntityIdOrderById(String entityType, Long entityId);
}
