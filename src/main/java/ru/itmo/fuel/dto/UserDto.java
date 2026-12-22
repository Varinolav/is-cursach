package ru.itmo.fuel.dto;

public record UserDto(Integer id, String login, String fullName, Integer roleId, String role, Integer stationId,
                      Integer depotId, Boolean active) {
}
