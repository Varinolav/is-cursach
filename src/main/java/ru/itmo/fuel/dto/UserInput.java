package ru.itmo.fuel.dto;

public record UserInput(String login, String password, String fullName, Integer roleId, Integer stationId,
                        Integer depotId, Boolean active) {
}
