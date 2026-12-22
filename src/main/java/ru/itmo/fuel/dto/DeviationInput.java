package ru.itmo.fuel.dto;

public record DeviationInput(Integer tripId, Integer deliveryId, String type, String description) {
}
