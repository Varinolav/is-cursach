package ru.itmo.fuel.dto;

/** Данные для создания или изменения учётной записи; пароль можно не указывать при изменении. */
public record UserInput(String login, String password, String fullName, Integer roleId, Integer stationId,
                        Integer depotId, Boolean active) {
}
