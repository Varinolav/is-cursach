package ru.itmo.fuel.repository;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Map;

/** Уровень хранения журнала операций (таблица operation_log, заполняется триггером log_change). */
@Repository
@RequiredArgsConstructor
public class AuditDao {
    private final JdbcTemplate jdbc;

    /** Параметр сеанса app.user_id, из которого триггер log_change берёт автора; действует до конца транзакции. */
    public void setSessionUser(Integer userId) {
        jdbc.queryForObject("SELECT set_config('app.user_id', ?, true)", String.class, String.valueOf(userId));
    }

    public List<Map<String, Object>> findHistory(String entityType, int entityId) {
        return jdbc.queryForList("""
                SELECT l.performed_at, l.action, l.entity_type, l.entity_id, u.full_name AS user_name,
                       l.details ->> 'status' AS status
                FROM operation_log l LEFT JOIN app_user u ON u.id = l.user_id
                WHERE l.entity_type = ? AND l.entity_id = ?
                ORDER BY l.id""", entityType, entityId);
    }
}
