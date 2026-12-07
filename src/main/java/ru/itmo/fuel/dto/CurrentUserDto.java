package ru.itmo.fuel.dto;

/** Вошедший пользователь. */
public record CurrentUserDto(Integer id, String login, String fullName, String role, Integer stationId, Integer depotId) {
}
