package ru.itmo.fuel.service;

import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import ru.itmo.fuel.config.ApiExceptionHandler;
import ru.itmo.fuel.entity.Deviation;
import ru.itmo.fuel.entity.Trip;
import ru.itmo.fuel.repository.DeliveryRepository;
import ru.itmo.fuel.repository.DeviationRepository;
import ru.itmo.fuel.security.CurrentUser;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Отклонения (UC-03): регистрация участником (FR-26), предварительный пересчёт оставшегося плана,
 * решение диспетчера (FR-27, FR-28), регистрация результата и закрытие.
 */
@Service
@RequiredArgsConstructor
public class DeviationService {
    private static final Set<String> ACTIVE_TRIP = Set.of("approved", "loading", "ready", "in_progress", "suspended");

    private final DeviationRepository deviations;
    private final DeliveryRepository deliveries;
    private final AuditService audit;
    private final TripService trips;
    private final PlatformTransactionManager transactionManager;

    public record DeviationDto(Integer tripId, Integer deliveryId, String type, String description) {
    }

    public record DecisionDto(String decision, BigDecimal volume) {
    }

    public List<Map<String, Object>> list(CurrentUser user) {
        List<Map<String, Object>> all = deviations.findAllWithTrip();
        if (user.is(CurrentUser.DISPATCHER) || user.is(CurrentUser.ADMIN)) {
            return all;
        }
        return all.stream().filter(dv -> trips.isParticipant(user, trips.trip((Integer) dv.get("trip_id"))))
                .toList();
    }

    /** Регистрация отклонения; выполняемый рейс приостанавливается до решения диспетчера. */
    @Transactional
    public Map<String, Object> register(CurrentUser user, DeviationDto dto) {
        audit.setUser(user.id());
        if (dto.tripId() == null || dto.type() == null || dto.description() == null || dto.description().isBlank()) {
            throw new BusinessException("Укажите рейс, тип и описание отклонения с фактическими данными");
        }
        Trip trip = trips.trip(dto.tripId());
        if (!trips.isParticipant(user, trip)) {
            throw BusinessException.forbidden();
        }
        if (!ACTIVE_TRIP.contains(trip.getStatus())) {
            throw new BusinessException("Рейс не исполняется: отклонение не может быть зарегистрировано");
        }
        if (dto.deliveryId() != null) {
            Map<String, Object> d = trips.delivery(dto.deliveryId());
            if (!d.get("trip_id").equals(dto.tripId())) {
                throw new BusinessException("Поставка не относится к выбранному рейсу");
            }
            if (user.is(CurrentUser.STATION_OPERATOR) && !d.get("station_id").equals(user.stationId())) {
                throw BusinessException.forbidden();
            }
        }
        Deviation deviation = new Deviation();
        deviation.setTripId(dto.tripId());
        deviation.setDeliveryId(dto.deliveryId());
        deviation.setType(dto.type());
        deviation.setDescription(dto.description());
        int id = deviations.save(deviation).getId();
        if ("in_progress".equals(trip.getStatus())) {
            trips.suspend(dto.tripId());
        }
        return Map.of("id", id);
    }

    /**
     * Пересчёт оставшейся части плана для выбранного решения без сохранения:
     * решение применяется процедурой resolve_deviation в транзакции, которая всегда откатывается.
     */
    public Map<String, Object> preview(CurrentUser user, int id, DecisionDto dto) {
        Deviation deviation = load(id);
        validate(deviation, dto);
        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        Map<String, Object> result = new LinkedHashMap<>();
        try {
            tx.executeWithoutResult(status -> {
                status.setRollbackOnly();
                deviations.resolveDeviation(id, dto.decision(), dto.volume());
                result.put("deliveries", deliveries.findByTrip(deviation.getTripId()));
            });
            result.put("allowed", true);
            result.put("message", "Решение допустимо: нарушений в оставшейся части рейса нет");
        } catch (DataAccessException e) {
            result.put("allowed", false);
            result.put("message", ApiExceptionHandler.databaseMessage(e));
        }
        return result;
    }

    /** Решение диспетчера; недопустимое решение отклоняется процедурой (альтернатива А1). */
    @Transactional
    public void decide(CurrentUser user, int id, DecisionDto dto) {
        audit.setUser(user.id());
        Deviation deviation = load(id);
        validate(deviation, dto);
        deviations.resolveDeviation(id, dto.decision(), dto.volume());
        trips.resumeIfNoOpenDeviations(deviation.getTripId());
    }

    /** Участник фиксирует результат выполнения решения. */
    @Transactional
    public void result(CurrentUser user, int id, String text) {
        audit.setUser(user.id());
        Deviation deviation = load(id);
        Trip trip = trips.trip(deviation.getTripId());
        if (!user.is(CurrentUser.DISPATCHER) && !trips.isParticipant(user, trip)) {
            throw BusinessException.forbidden();
        }
        if (!"decided".equals(deviation.getStatus())) {
            throw new BusinessException("Результат регистрируется после решения диспетчера");
        }
        if (text == null || text.isBlank()) {
            throw new BusinessException("Опишите результат выполненного действия");
        }
        deviations.setResult(id, text);
    }

    /** Закрытие отклонения после проверки результата диспетчером. */
    @Transactional
    public void close(CurrentUser user, int id) {
        audit.setUser(user.id());
        Deviation deviation = load(id);
        if (!"decided".equals(deviation.getStatus())) {
            throw new BusinessException("Закрыть можно только отклонение с принятым решением");
        }
        if (deviation.getResult() == null) {
            throw new BusinessException("Участник ещё не зарегистрировал результат выполнения решения");
        }
        deviations.close(id);
    }

    private void validate(Deviation deviation, DecisionDto dto) {
        if (!"open".equals(deviation.getStatus())) {
            throw new BusinessException("Решение по этому отклонению уже принято");
        }
        if (dto.decision() == null) {
            throw new BusinessException("Выберите решение");
        }
        boolean needsDelivery = !dto.decision().equals("wait");
        if (needsDelivery && deviation.getDeliveryId() == null) {
            throw new BusinessException("Для этого решения отклонение должно относиться к конкретной поставке");
        }
        if (dto.decision().equals("partial_discharge")) {
            if (dto.volume() == null || dto.volume().signum() <= 0) {
                throw new BusinessException("Для частичного слива укажите объём больше 0");
            }
        }
    }

    private Deviation load(int id) {
        return deviations.findById(id).orElseThrow(() -> BusinessException.notFound("Отклонение"));
    }
}
