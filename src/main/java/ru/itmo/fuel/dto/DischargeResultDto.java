package ru.itmo.fuel.dto;

import java.util.List;

public record DischargeResultDto(boolean movementAllowed, List<String> warnings) {
}
