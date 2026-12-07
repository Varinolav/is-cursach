package ru.itmo.fuel.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import ru.itmo.fuel.dto.*;
import ru.itmo.fuel.security.CurrentUser;
import ru.itmo.fuel.service.UserService;

import java.util.List;

/** Вход и учётные записи: текущий пользователь (FR-01), управление пользователями и ролями (FR-04). */
@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class UserController {
    private final UserService users;

    /** Данные вошедшего пользователя; позволяет проверить логин и пароль. */
    @GetMapping("/auth/me")
    public CurrentUserDto me(@AuthenticationPrincipal CurrentUser user) {
        return users.me(user);
    }

    @GetMapping("/roles")
    public List<RoleDto> roles() {
        return users.roles();
    }

    /** Список водителей — нужен диспетчеру при назначении рейса. */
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
