package ru.itmo.fuel.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import ru.itmo.fuel.dto.HistoryDto;
import ru.itmo.fuel.entity.AppUser;
import ru.itmo.fuel.entity.OperationLog;
import ru.itmo.fuel.repository.AppUserRepository;
import ru.itmo.fuel.repository.OperationLogRepository;

import java.util.List;

/**
 * Журнал операций. Триггер log_change записывает изменения заявок, рейсов, поставок и отклонений;
 * автора он берёт из параметра сеанса app.user_id, который устанавливается здесь
 * в начале каждой изменяющей транзакции.
 */
@Service
@RequiredArgsConstructor
public class AuditService {
    private final OperationLogRepository log;
    private final AppUserRepository users;

    /** Вызывается внутри транзакции: параметр действует до её конца. */
    public void setUser(Integer userId) {
        log.setSessionUser(String.valueOf(userId));
    }

    /** История изменений объекта: когда, какое действие, кто, состояние после изменения (FR-32). */
    public List<HistoryDto> history(String entityType, int entityId) {
        return log.findByEntityTypeAndEntityIdOrderById(entityType, (long) entityId).stream()
                .map(this::toDto)
                .toList();
    }

    private HistoryDto toDto(OperationLog entry) {
        String userName = entry.getUserId() == null ? null
                : users.findById(entry.getUserId()).map(AppUser::getFullName).orElse(null);
        Object status = entry.getDetails() == null ? null : entry.getDetails().get("status");
        return new HistoryDto(entry.getPerformedAt(), entry.getAction(), userName,
                status == null ? null : status.toString());
    }
}
