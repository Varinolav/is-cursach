package ru.itmo.fuel.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.itmo.fuel.entity.FuelRequest;
import ru.itmo.fuel.entity.RequestLine;
import ru.itmo.fuel.entity.Tank;
import ru.itmo.fuel.repository.DeliveryRepository;
import ru.itmo.fuel.repository.FuelRequestRepository;
import ru.itmo.fuel.repository.RequestLineRepository;
import ru.itmo.fuel.repository.TankRepository;
import ru.itmo.fuel.security.CurrentUser;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Заявки АЗС: создание, редактирование черновика, подача, отмена, просмотр и степень исполнения. */
@Service
@RequiredArgsConstructor
public class RequestService {
    private final FuelRequestRepository requests;
    private final RequestLineRepository lines;
    private final TankRepository tanks;
    private final DeliveryRepository deliveries;
    private final AuditService audit;

    public record LineDto(Integer tankId, BigDecimal minVolume, BigDecimal maxVolume, BigDecimal preferredVolume,
                          OffsetDateTime windowStart, OffsetDateTime windowEnd, Boolean needsPump) {
    }

    public record RequestDto(String comment, List<LineDto> lines) {
    }

    /** Список заявок: оператор АЗС видит заявки своей станции, диспетчер и администратор — все. */
    public List<Map<String, Object>> list(CurrentUser user, String status) {
        Integer stationId = user.is(CurrentUser.STATION_OPERATOR) ? user.stationId() : null;
        if (user.is(CurrentUser.DEPOT_OPERATOR) || user.is(CurrentUser.DRIVER)) {
            throw BusinessException.forbidden();
        }
        return requests.findWithTotals(stationId, status);
    }

    /** Карточка заявки: состояние, строки со степенью исполнения (FR-30), история (FR-32). */
    public Map<String, Object> get(CurrentUser user, int id) {
        FuelRequest r = load(id);
        if (user.is(CurrentUser.STATION_OPERATOR) && !r.getStationId().equals(user.stationId())) {
            throw BusinessException.forbidden();
        }
        Map<String, Object> result = new LinkedHashMap<>(requests.findDetails(id));
        result.put("lines", lines.findWithProgress(id));
        result.put("deliveries", deliveries.findByRequest(id));
        result.put("history", audit.history("fuel_request", id));
        return result;
    }

    @Transactional
    public Map<String, Object> create(CurrentUser user, RequestDto dto) {
        audit.setUser(user.id());
        FuelRequest r = new FuelRequest();
        r.setStationId(user.stationId());
        r.setComment(dto.comment());
        r = requests.saveAndFlush(r);
        saveLines(r, dto.lines());
        return Map.of("id", r.getId());
    }

    /** Редактировать можно только черновик (FR-06). */
    @Transactional
    public void update(CurrentUser user, int id, RequestDto dto) {
        audit.setUser(user.id());
        FuelRequest r = ownDraft(user, id);
        r.setComment(dto.comment());
        requests.saveAndFlush(r);
        lines.deleteByRequestId(id);
        lines.flush();
        saveLines(r, dto.lines());
    }

    /** Подача заявки диспетчеру: черновик → подана. */
    @Transactional
    public void submit(CurrentUser user, int id) {
        audit.setUser(user.id());
        FuelRequest r = ownDraft(user, id);
        if (lines.findByRequestIdOrderById(id).isEmpty()) {
            throw new BusinessException("В заявке нет ни одной строки");
        }
        r.setStatus("submitted");
        r.setSubmittedAt(OffsetDateTime.now());
        requests.saveAndFlush(r);
    }

    /** Отмена ещё не запланированной заявки. */
    @Transactional
    public void cancel(CurrentUser user, int id) {
        audit.setUser(user.id());
        FuelRequest r = load(id);
        if (!r.getStationId().equals(user.stationId())) {
            throw BusinessException.forbidden();
        }
        if (!r.getStatus().equals("draft") && !r.getStatus().equals("submitted")) {
            throw new BusinessException("Отменить можно только черновик или поданную заявку");
        }
        r.setStatus("cancelled");
        requests.saveAndFlush(r);
    }

    private void saveLines(FuelRequest r, List<LineDto> dtos) {
        if (dtos == null) {
            return;
        }
        for (LineDto d : dtos) {
            Tank tank = tanks.findById(d.tankId()).orElseThrow(() -> BusinessException.notFound("Резервуар"));
            if (!tank.getStationId().equals(r.getStationId())) {
                throw new BusinessException("Резервуар " + tank.getNumber() + " не относится к АЗС заявки");
            }
            if (d.minVolume() == null || d.maxVolume() == null || d.windowStart() == null || d.windowEnd() == null) {
                throw new BusinessException("В строке заявки нужно указать объёмы и окно приёма");
            }
            if (d.minVolume().signum() <= 0 || d.minVolume().compareTo(d.maxVolume()) > 0) {
                throw new BusinessException("Минимальный объём должен быть больше 0 и не больше максимального");
            }
            if (d.preferredVolume() != null && (d.preferredVolume().compareTo(d.minVolume()) < 0
                    || d.preferredVolume().compareTo(d.maxVolume()) > 0)) {
                throw new BusinessException("Предпочтительный объём должен лежать между минимальным и максимальным");
            }
            if (!d.windowStart().isBefore(d.windowEnd())) {
                throw new BusinessException("Начало окна приёма должно быть раньше его окончания");
            }
            if (d.maxVolume().compareTo(tank.getCapacity()) > 0) {
                throw new BusinessException("Максимальный объём больше вместимости резервуара " + tank.getNumber());
            }
            RequestLine l = new RequestLine();
            l.setRequestId(r.getId());
            l.setTankId(d.tankId());
            l.setMinVolume(d.minVolume());
            l.setMaxVolume(d.maxVolume());
            l.setPreferredVolume(d.preferredVolume());
            l.setWindowStart(d.windowStart());
            l.setWindowEnd(d.windowEnd());
            l.setNeedsPump(Boolean.TRUE.equals(d.needsPump()));
            // интервал объёма и окно проверяются ограничениями CHECK таблицы request_line
            lines.saveAndFlush(l);
        }
    }

    private FuelRequest ownDraft(CurrentUser user, int id) {
        FuelRequest r = load(id);
        if (!r.getStationId().equals(user.stationId())) {
            throw BusinessException.forbidden();
        }
        if (!r.getStatus().equals("draft")) {
            throw new BusinessException("Изменять можно только черновик заявки");
        }
        return r;
    }

    private FuelRequest load(int id) {
        return requests.findById(id).orElseThrow(() -> BusinessException.notFound("Заявка"));
    }
}
