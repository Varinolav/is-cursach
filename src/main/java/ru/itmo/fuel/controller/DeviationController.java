package ru.itmo.fuel.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import ru.itmo.fuel.security.CurrentUser;
import ru.itmo.fuel.service.DeviationService;

import java.util.List;
import java.util.Map;

/** Урегулирование отклонений (UC-03). */
@RestController
@RequestMapping("/api/deviations")
@RequiredArgsConstructor
public class DeviationController {
    private final DeviationService service;

    public record ResultDto(String result) {
    }

    @GetMapping
    public List<Map<String, Object>> list(@AuthenticationPrincipal CurrentUser user) {
        return service.list(user);
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('DEPOT_OPERATOR', 'DRIVER', 'STATION_OPERATOR')")
    public Map<String, Object> register(@AuthenticationPrincipal CurrentUser user,
                                        @RequestBody DeviationService.DeviationDto dto) {
        return service.register(user, dto);
    }

    @PostMapping("/{id}/preview")
    @PreAuthorize("hasRole('DISPATCHER')")
    public Map<String, Object> preview(@AuthenticationPrincipal CurrentUser user, @PathVariable int id,
                                       @RequestBody DeviationService.DecisionDto dto) {
        return service.preview(user, id, dto);
    }

    @PostMapping("/{id}/decide")
    @PreAuthorize("hasRole('DISPATCHER')")
    public void decide(@AuthenticationPrincipal CurrentUser user, @PathVariable int id,
                       @RequestBody DeviationService.DecisionDto dto) {
        service.decide(user, id, dto);
    }

    @PostMapping("/{id}/result")
    @PreAuthorize("hasAnyRole('DISPATCHER', 'DEPOT_OPERATOR', 'DRIVER', 'STATION_OPERATOR')")
    public void result(@AuthenticationPrincipal CurrentUser user, @PathVariable int id, @RequestBody ResultDto dto) {
        service.result(user, id, dto.result());
    }

    @PostMapping("/{id}/close")
    @PreAuthorize("hasRole('DISPATCHER')")
    public void close(@AuthenticationPrincipal CurrentUser user, @PathVariable int id) {
        service.close(user, id);
    }
}
