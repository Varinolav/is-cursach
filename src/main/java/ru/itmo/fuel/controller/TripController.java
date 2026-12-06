package ru.itmo.fuel.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import ru.itmo.fuel.security.CurrentUser;
import ru.itmo.fuel.service.PlannerService;
import ru.itmo.fuel.service.TripService;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/** Планирование (UC-01) и исполнение рейса (UC-02). */
@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class TripController {
    private final TripService trips;
    private final PlannerService planner;

    public record VolumeDto(BigDecimal volume) {
    }

    public record CompleteDto(String residualAction) {
    }

    @GetMapping("/trips")
    public List<Map<String, Object>> list(@AuthenticationPrincipal CurrentUser user) {
        return trips.list(user);
    }

    @GetMapping("/trips/{id}")
    public Map<String, Object> get(@AuthenticationPrincipal CurrentUser user, @PathVariable int id) {
        return trips.get(user, id);
    }

    // --- диспетчер ---

    @PostMapping("/trips/plan")
    @PreAuthorize("hasRole('DISPATCHER')")
    public Map<String, Object> plan(@AuthenticationPrincipal CurrentUser user,
                                    @RequestBody PlannerService.PlanDto dto) {
        return planner.plan(user, dto);
    }

    @PostMapping("/trips/{id}/approve")
    @PreAuthorize("hasRole('DISPATCHER')")
    public void approve(@AuthenticationPrincipal CurrentUser user, @PathVariable int id) {
        trips.approve(user, id);
    }

    @PostMapping("/trips/{id}/cancel")
    @PreAuthorize("hasRole('DISPATCHER')")
    public void cancel(@AuthenticationPrincipal CurrentUser user, @PathVariable int id) {
        trips.cancel(user, id);
    }

    @PostMapping("/trips/{id}/complete")
    @PreAuthorize("hasRole('DISPATCHER')")
    public void complete(@AuthenticationPrincipal CurrentUser user, @PathVariable int id,
                         @RequestBody CompleteDto dto) {
        trips.complete(user, id, dto.residualAction());
    }

    // --- оператор нефтебазы ---

    @PostMapping("/trips/{id}/start-loading")
    @PreAuthorize("hasRole('DEPOT_OPERATOR')")
    public void startLoading(@AuthenticationPrincipal CurrentUser user, @PathVariable int id) {
        trips.startLoading(user, id);
    }

    @PutMapping("/trips/{id}/loads/{loadId}")
    @PreAuthorize("hasRole('DEPOT_OPERATOR')")
    public void setActual(@AuthenticationPrincipal CurrentUser user, @PathVariable int id, @PathVariable int loadId,
                          @RequestBody VolumeDto dto) {
        trips.setActualVolume(user, id, loadId, dto.volume());
    }

    @PostMapping("/trips/{id}/confirm-loading")
    @PreAuthorize("hasRole('DEPOT_OPERATOR')")
    public void confirmLoading(@AuthenticationPrincipal CurrentUser user, @PathVariable int id) {
        trips.confirmLoading(user, id);
    }

    // --- водитель ---

    @PostMapping("/trips/{id}/depart")
    @PreAuthorize("hasRole('DRIVER')")
    public void depart(@AuthenticationPrincipal CurrentUser user, @PathVariable int id) {
        trips.depart(user, id);
    }

    @PostMapping("/stops/{stopId}/arrive")
    @PreAuthorize("hasRole('DRIVER')")
    public void arrive(@AuthenticationPrincipal CurrentUser user, @PathVariable int stopId) {
        trips.arrive(user, stopId);
    }

    @PostMapping("/deliveries/{id}/start")
    @PreAuthorize("hasRole('DRIVER')")
    public void startDischarge(@AuthenticationPrincipal CurrentUser user, @PathVariable int id) {
        trips.startDischarge(user, id);
    }

    @PostMapping("/deliveries/{id}/finish")
    @PreAuthorize("hasRole('DRIVER')")
    public Map<String, Object> finishDischarge(@AuthenticationPrincipal CurrentUser user, @PathVariable int id,
                                               @RequestBody VolumeDto dto) {
        return trips.finishDischarge(user, id, dto.volume());
    }

    // --- оператор АЗС ---

    @PostMapping("/deliveries/{id}/admit")
    @PreAuthorize("hasRole('STATION_OPERATOR')")
    public void admit(@AuthenticationPrincipal CurrentUser user, @PathVariable int id) {
        trips.admit(user, id);
    }

    @PostMapping("/deliveries/{id}/accept")
    @PreAuthorize("hasRole('STATION_OPERATOR')")
    public void accept(@AuthenticationPrincipal CurrentUser user, @PathVariable int id, @RequestBody VolumeDto dto) {
        trips.accept(user, id, dto.volume());
    }
}
