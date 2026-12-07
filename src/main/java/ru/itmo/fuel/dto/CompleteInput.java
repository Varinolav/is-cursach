package ru.itmo.fuel.dto;

/** Решение по остатку топлива при завершении рейса: no_residual или return_to_depot. */
public record CompleteInput(String residualAction) {
}
