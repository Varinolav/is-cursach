package ru.itmo.fuel.dto;

import java.math.BigDecimal;

/** Объём в литрах (факт загрузки, отпущенный или принятый объём). */
public record VolumeInput(BigDecimal volume) {
}
