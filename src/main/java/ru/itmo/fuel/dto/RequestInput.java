package ru.itmo.fuel.dto;

import java.util.List;

public record RequestInput(String comment, List<RequestLineInput> lines) {
}
