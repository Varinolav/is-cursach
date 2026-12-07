package ru.itmo.fuel.dto;

/** Регистрация отклонения участником рейса (FR-26). */
public record DeviationInput(Integer tripId, Integer deliveryId, String type, String description) {
}
