package ru.itmo.fuel.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import ru.itmo.fuel.entity.OperationLog;

import java.util.List;
import java.util.Map;

/** Журнал операций (operation_log), который заполняет триггер log_change. */
public interface OperationLogRepository extends JpaRepository<OperationLog, Long> {

    /** Параметр сеанса app.user_id, из которого log_change берёт автора; действует до конца транзакции. */
    @Query(value = "SELECT set_config('app.user_id', :userId, true)", nativeQuery = true)
    String setSessionUser(String userId);

    @Query(value = """
            SELECT l.performed_at, l.action, l.entity_type, l.entity_id, u.full_name AS user_name,
                   l.details ->> 'status' AS status
            FROM operation_log l LEFT JOIN app_user u ON u.id = l.user_id
            WHERE l.entity_type = :entityType AND l.entity_id = :entityId
            ORDER BY l.id""", nativeQuery = true)
    List<Map<String, Object>> findHistory(String entityType, long entityId);
}
