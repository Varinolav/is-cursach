package ru.itmo.fuel.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.OffsetDateTime;
import java.util.Map;

/** Запись журнала операций; создаётся только триггером log_change, приложение её читает. */
@Getter
@Setter
@Entity
@Table(name = "operation_log")
public class OperationLog {
    @Id
    private Long id;

    private Integer userId;
    private OffsetDateTime performedAt;
    private String action;
    private String entityType;
    private Long entityId;

    /** Состояние записи после изменения (jsonb). */
    @JdbcTypeCode(SqlTypes.JSON)
    private Map<String, Object> details;
}
