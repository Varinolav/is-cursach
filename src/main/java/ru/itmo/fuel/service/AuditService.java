package ru.itmo.fuel.service;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

/**
 * Журнал операций. Триггер log_change записывает изменения заявок, рейсов, поставок и отклонений;
 * автора он берёт из параметра сеанса app.user_id, который устанавливается здесь
 * в начале каждой изменяющей транзакции.
 */
@Service
@RequiredArgsConstructor
public class AuditService {
    private final JdbcTemplate jdbc;

    /** Вызывается внутри транзакции: параметр действует до её конца. */
    public void setUser(Integer userId) {
        jdbc.queryForObject("SELECT set_config('app.user_id', ?, true)", String.class, String.valueOf(userId));
    }

    public List<Map<String, Object>> history(String entityType, int entityId) {
        return jdbc.queryForList("""
                SELECT l.performed_at, l.action, l.entity_type, l.entity_id, u.full_name AS user_name,
                       l.details ->> 'status' AS status
                FROM operation_log l LEFT JOIN app_user u ON u.id = l.user_id
                WHERE l.entity_type = ? AND l.entity_id = ?
                ORDER BY l.id""", entityType, entityId);
    }
}
