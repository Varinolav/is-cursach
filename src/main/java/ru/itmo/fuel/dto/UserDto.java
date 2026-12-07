package ru.itmo.fuel.dto;

/** Учётная запись пользователя. */
public record UserDto(Integer id, String login, String fullName, Integer roleId, String role, Integer stationId,
                      Integer depotId, Boolean active) {
}
