package ru.itmo.fuel.service;

import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import ru.itmo.fuel.config.ApiExceptionHandler;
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

    private final JdbcTemplate jdbc;
    private final AuditService audit;
    private final TripService trips;
    private final PlatformTransactionManager transactionManager;

    public record DeviationDto(Integer tripId, Integer deliveryId, String type, String description) {
    }

    public record DecisionDto(String decision, BigDecimal volume) {
    }

    public List<Map<String, Object>> list(CurrentUser user) {
        List<Map<String, Object>> all = jdbc.queryForList("""
                SELECT dv.*, t.status AS trip_status, t.depot_id, t.driver_id, tk.reg_number,
                       d.planned_volume AS delivery_planned, s.name AS station_name
                FROM deviation dv JOIN trip t ON t.id = dv.trip_id JOIN truck tk ON tk.id = t.truck_id
                LEFT JOIN delivery d ON d.id = dv.delivery_id
                LEFT JOIN trip_stop ts ON ts.id = d.stop_id LEFT JOIN station s ON s.id = ts.station_id
                ORDER BY dv.status = 'closed', dv.registered_at DESC""");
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
        Map<String, Object> trip = trips.trip(dto.tripId());
        if (!trips.isParticipant(user, trip)) {
            throw BusinessException.forbidden();
        }
        if (!ACTIVE_TRIP.contains((String) trip.get("status"))) {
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
        Integer id = jdbc.queryForObject("""
                INSERT INTO deviation (trip_id, delivery_id, type, description)
                VALUES (?, ?, ?::deviation_type, ?) RETURNING id""", Integer.class,
                dto.tripId(), dto.deliveryId(), dto.type(), dto.description());
        if ("in_progress".equals(trip.get("status"))) {
            jdbc.update("UPDATE trip SET status = 'suspended' WHERE id = ?", dto.tripId());
        }
        return Map.of("id", id);
    }

    /**
     * Пересчёт оставшейся части плана для выбранного решения без сохранения:
     * решение применяется процедурой resolve_deviation в транзакции, которая всегда откатывается.
     */
    public Map<String, Object> preview(CurrentUser user, int id, DecisionDto dto) {
        Map<String, Object> deviation = load(id);
        validate(deviation, dto);
        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        Map<String, Object> result = new LinkedHashMap<>();
        try {
            tx.executeWithoutResult(status -> {
                status.setRollbackOnly();
                jdbc.update("CALL resolve_deviation(?, ?::deviation_decision, ?)", id, dto.decision(), dto.volume());
                result.put("deliveries", jdbc.queryForList("""
                        SELECT d.id, d.status, d.planned_volume, s.seq_no, st.name AS station_name,
                               c.number AS compartment_number
                        FROM delivery d JOIN trip_stop s ON s.id = d.stop_id JOIN station st ON st.id = s.station_id
                        JOIN compartment_load l ON l.id = d.compartment_load_id
                        JOIN compartment c ON c.id = l.compartment_id
                        WHERE s.trip_id = ? ORDER BY s.seq_no, d.id""", deviation.get("trip_id")));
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
        Map<String, Object> deviation = load(id);
        validate(deviation, dto);
        jdbc.update("CALL resolve_deviation(?, ?::deviation_decision, ?)", id, dto.decision(), dto.volume());
        int tripId = (Integer) deviation.get("trip_id");
        if (trips.openDeviations(tripId) == 0) {
            jdbc.update("UPDATE trip SET status = 'in_progress' WHERE id = ? AND status = 'suspended'", tripId);
        }
    }

    /** Участник фиксирует результат выполнения решения. */
    @Transactional
    public void result(CurrentUser user, int id, String text) {
        audit.setUser(user.id());
        Map<String, Object> deviation = load(id);
        Map<String, Object> trip = trips.trip((Integer) deviation.get("trip_id"));
        if (!user.is(CurrentUser.DISPATCHER) && !trips.isParticipant(user, trip)) {
            throw BusinessException.forbidden();
        }
        if (!"decided".equals(deviation.get("status"))) {
            throw new BusinessException("Результат регистрируется после решения диспетчера");
        }
        if (text == null || text.isBlank()) {
            throw new BusinessException("Опишите результат выполненного действия");
        }
        jdbc.update("UPDATE deviation SET result = ? WHERE id = ?", text, id);
    }

    /** Закрытие отклонения после проверки результата диспетчером. */
    @Transactional
    public void close(CurrentUser user, int id) {
        audit.setUser(user.id());
        Map<String, Object> deviation = load(id);
        if (!"decided".equals(deviation.get("status"))) {
            throw new BusinessException("Закрыть можно только отклонение с принятым решением");
        }
        if (deviation.get("result") == null) {
            throw new BusinessException("Участник ещё не зарегистрировал результат выполнения решения");
        }
        jdbc.update("UPDATE deviation SET status = 'closed', closed_at = now() WHERE id = ?", id);
    }

    private void validate(Map<String, Object> deviation, DecisionDto dto) {
        if (!"open".equals(deviation.get("status"))) {
            throw new BusinessException("Решение по этому отклонению уже принято");
        }
        if (dto.decision() == null) {
            throw new BusinessException("Выберите решение");
        }
        boolean needsDelivery = !dto.decision().equals("wait");
        if (needsDelivery && deviation.get("delivery_id") == null) {
            throw new BusinessException("Для этого решения отклонение должно относиться к конкретной поставке");
        }
        if (dto.decision().equals("partial_discharge")) {
            if (dto.volume() == null || dto.volume().signum() <= 0) {
                throw new BusinessException("Для частичного слива укажите объём больше 0");
            }
        }
    }

    private Map<String, Object> load(int id) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT *, status::text AS status FROM deviation WHERE id = ?", id);
        if (rows.isEmpty()) {
            throw BusinessException.notFound("Отклонение");
        }
        return rows.get(0);
    }
}
