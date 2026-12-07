package ru.itmo.fuel.dto;

/** Нарушение плана рейса, найденное функцией check_trip_plan. */
public record PlanViolationDto(String ruleCode, String details) {
}
