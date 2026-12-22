package ru.itmo.fuel.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import ru.itmo.fuel.dto.*;
import ru.itmo.fuel.security.CurrentUser;
import ru.itmo.fuel.service.UserService;

import java.util.List;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class UserController {
    private final UserService users;

    @GetMapping("/auth/me")
    public CurrentUserDto me(@AuthenticationPrincipal CurrentUser user) {
        return users.me(user);
    }

    @GetMapping("/roles")
    public List<RoleDto> roles() {
        return users.roles();
    }

    @GetMapping("/drivers")
    @PreAuthorize("hasAnyRole('ADMIN', 'DISPATCHER')")
    public List<DriverDto> drivers() {
        return users.drivers();
    }

    @GetMapping("/users")
    @PreAuthorize("hasRole('ADMIN')")
    public List<UserDto> list() {
        return users.list();
    }

    @PostMapping("/users")
    @PreAuthorize("hasRole('ADMIN')")
    public IdDto create(@RequestBody UserInput dto) {
        return users.create(dto);
    }

    @PutMapping("/users/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public IdDto update(@PathVariable int id, @RequestBody UserInput dto) {
        return users.update(id, dto);
    }
}
