package ru.itmo.fuel.dto;

public record CurrentUserDto(Integer id, String login, String fullName, String role, Integer stationId, Integer depotId) {
}
