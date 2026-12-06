package ru.itmo.fuel.service;

import lombok.Getter;
import org.springframework.http.HttpStatus;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Нарушение правила предметной области или прав доступа; сообщение показывается пользователю. */
@Getter
public class BusinessException extends RuntimeException {
    private final HttpStatus status;
    private final List<String> reasons;

    public BusinessException(String message) {
        this(HttpStatus.BAD_REQUEST, message, List.of());
    }

    public BusinessException(HttpStatus status, String message) {
        this(status, message, List.of());
    }

    public BusinessException(HttpStatus status, String message, List<String> reasons) {
        super(message);
        this.status = status;
        this.reasons = reasons;
    }

    public static BusinessException forbidden() {
        return new BusinessException(HttpStatus.FORBIDDEN, "Операция недоступна: объект не относится к вашей АЗС, нефтебазе или рейсу");
    }

    public static BusinessException notFound(String what) {
        return new BusinessException(HttpStatus.NOT_FOUND, what + " не найден(а)");
    }

    public Map<String, Object> body() {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("message", getMessage());
        if (!reasons.isEmpty()) {
            body.put("reasons", reasons);
        }
        return body;
    }
}
