package ru.itmo.fuel.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import ru.itmo.fuel.dto.HistoryDto;
import ru.itmo.fuel.entity.AppUser;
import ru.itmo.fuel.entity.OperationLog;
import ru.itmo.fuel.repository.AppUserRepository;
import ru.itmo.fuel.repository.OperationLogRepository;

import java.util.List;

@Service
@RequiredArgsConstructor
public class AuditService {
    private final OperationLogRepository log;
    private final AppUserRepository users;

    public void setUser(Integer userId) {
        log.setSessionUser(String.valueOf(userId));
    }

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
