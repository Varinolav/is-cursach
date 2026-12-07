package ru.itmo.fuel.dto;

import java.util.List;

/** Заявка АЗС: комментарий и строки. */
public record RequestInput(String comment, List<RequestLineInput> lines) {
}
