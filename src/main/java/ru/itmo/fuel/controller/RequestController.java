package ru.itmo.fuel.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import ru.itmo.fuel.dto.IdDto;
import ru.itmo.fuel.dto.RequestDetailsDto;
import ru.itmo.fuel.dto.RequestInput;
import ru.itmo.fuel.dto.RequestSummaryDto;
import ru.itmo.fuel.security.CurrentUser;
import ru.itmo.fuel.service.RequestService;

import java.util.List;

/** Заявки АЗС (UC-01, FR-05, FR-06, FR-08, FR-30, FR-32). */
@RestController
@RequestMapping("/api/requests")
@RequiredArgsConstructor
public class RequestController {
    private final RequestService service;

    @GetMapping
    public List<RequestSummaryDto> list(@AuthenticationPrincipal CurrentUser user,
                                         @RequestParam(required = false) String status) {
        return service.list(user, status);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'DISPATCHER', 'STATION_OPERATOR')")
    public RequestDetailsDto get(@AuthenticationPrincipal CurrentUser user, @PathVariable int id) {
        return service.get(user, id);
    }

    @PostMapping
    @PreAuthorize("hasRole('STATION_OPERATOR')")
    public IdDto create(@AuthenticationPrincipal CurrentUser user, @RequestBody RequestInput dto) {
        return service.create(user, dto);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('STATION_OPERATOR')")
    public void update(@AuthenticationPrincipal CurrentUser user, @PathVariable int id,
                       @RequestBody RequestInput dto) {
        service.update(user, id, dto);
    }

    @PostMapping("/{id}/submit")
    @PreAuthorize("hasRole('STATION_OPERATOR')")
    public void submit(@AuthenticationPrincipal CurrentUser user, @PathVariable int id) {
        service.submit(user, id);
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasRole('STATION_OPERATOR')")
    public void cancel(@AuthenticationPrincipal CurrentUser user, @PathVariable int id) {
        service.cancel(user, id);
    }
}
