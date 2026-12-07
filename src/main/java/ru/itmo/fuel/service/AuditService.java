package ru.itmo.fuel.service;

import lombok.RequiredArgsConstructor;
import ru.itmo.fuel.repository.OperationLogRepository;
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
    private final OperationLogRepository log;

    /** Вызывается внутри транзакции: параметр действует до её конца. */
    public void setUser(Integer userId) {
        log.setSessionUser(String.valueOf(userId));
    }

    public List<Map<String, Object>> history(String entityType, int entityId) {
        return log.findHistory(entityType, entityId);
    }
}
