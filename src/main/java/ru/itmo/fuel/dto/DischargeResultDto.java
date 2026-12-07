package ru.itmo.fuel.dto;

import java.util.List;

/** Результат завершения слива: допустимо ли дальнейшее движение (BR-06, BR-09, BR-10). */
public record DischargeResultDto(boolean movementAllowed, List<String> warnings) {
}
