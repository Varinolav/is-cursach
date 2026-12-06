package ru.itmo.fuel.config;

import org.postgresql.util.PSQLException;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import ru.itmo.fuel.service.BusinessException;

import java.util.Map;

/**
 * Преобразует ошибки в ответ {"message": "..."}.
 * Сообщения триггеров и процедур PostgreSQL (RAISE EXCEPTION) передаются пользователю как есть.
 */
@RestControllerAdvice
public class ApiExceptionHandler {

    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<Map<String, Object>> business(BusinessException e) {
        return ResponseEntity.status(e.getStatus()).body(e.body());
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<Map<String, Object>> denied(AccessDeniedException e) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("message", "Недостаточно прав для операции"));
    }

    @ExceptionHandler(DataAccessException.class)
    public ResponseEntity<Map<String, Object>> database(DataAccessException e) {
        return ResponseEntity.badRequest().body(Map.of("message", databaseMessage(e)));
    }

    public static String databaseMessage(Throwable e) {
        for (Throwable t = e; t != null; t = t.getCause()) {
            if (t instanceof PSQLException p && p.getServerErrorMessage() != null) {
                String msg = p.getServerErrorMessage().getMessage();
                if ("23503".equals(p.getSQLState())) {
                    return "Запись используется другими данными и не может быть удалена или изменена: " + msg;
                }
                return msg;
            }
        }
        return "Ошибка базы данных: " + e.getMessage();
    }
}
