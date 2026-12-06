package ru.itmo.fuel.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import ru.itmo.fuel.entity.AppRole;
import ru.itmo.fuel.entity.AppUser;
import ru.itmo.fuel.repository.AppRoleRepository;
import ru.itmo.fuel.repository.AppUserRepository;
import ru.itmo.fuel.security.CurrentUser;
import ru.itmo.fuel.service.BusinessException;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Вход и учётные записи: текущий пользователь (FR-01), управление пользователями и ролями (FR-04). */
@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class UserController {
    private final AppUserRepository users;
    private final AppRoleRepository roles;
    private final PasswordEncoder passwordEncoder;
    private final JdbcTemplate jdbc;

    /** Данные вошедшего пользователя; используется клиентом для проверки логина и пароля. */
    @GetMapping("/auth/me")
    public Map<String, Object> me(@AuthenticationPrincipal CurrentUser user) {
        Map<String, Object> me = new LinkedHashMap<>();
        me.put("id", user.id());
        me.put("login", user.login());
        me.put("full_name", user.fullName());
        me.put("role", user.role());
        me.put("station_id", user.stationId());
        me.put("depot_id", user.depotId());
        return me;
    }

    @GetMapping("/roles")
    public List<AppRole> roles() {
        return roles.findAll();
    }

    /** Список водителей — нужен диспетчеру при назначении рейса. */
    @GetMapping("/drivers")
    @PreAuthorize("hasAnyRole('ADMIN', 'DISPATCHER')")
    public List<Map<String, Object>> drivers() {
        return jdbc.queryForList("""
                SELECT u.id, u.full_name FROM app_user u JOIN app_role r ON r.id = u.role_id
                WHERE r.name = 'driver' AND u.is_active ORDER BY u.id""");
    }

    @GetMapping("/users")
    @PreAuthorize("hasRole('ADMIN')")
    public List<Map<String, Object>> list() {
        return jdbc.queryForList("""
                SELECT u.id, u.login, u.full_name, u.role_id, r.name AS role, u.station_id, u.depot_id,
                       u.is_active AS active
                FROM app_user u JOIN app_role r ON r.id = u.role_id ORDER BY u.id""");
    }

    public record UserDto(String login, String password, String fullName, Integer roleId,
                          Integer stationId, Integer depotId, Boolean active) {
    }

    @PostMapping("/users")
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public Map<String, Object> create(@RequestBody UserDto dto) {
        if (dto.password() == null || dto.password().length() < 6) {
            throw new BusinessException("Пароль должен содержать не менее 6 символов");
        }
        return save(new AppUser(), dto);
    }

    @PutMapping("/users/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public Map<String, Object> update(@PathVariable Integer id, @RequestBody UserDto dto) {
        AppUser user = users.findById(id).orElseThrow(() -> BusinessException.notFound("Пользователь"));
        return save(user, dto);
    }

    private Map<String, Object> save(AppUser user, UserDto dto) {
        user.setLogin(dto.login());
        user.setFullName(dto.fullName());
        user.setRoleId(dto.roleId());
        // привязка к АЗС / нефтебазе проверяется триггером trg_app_user_role_check
        user.setStationId(dto.stationId());
        user.setDepotId(dto.depotId());
        user.setActive(dto.active() == null || dto.active());
        if (dto.password() != null && !dto.password().isBlank()) {
            user.setPasswordHash(passwordEncoder.encode(dto.password()));
        }
        user = users.saveAndFlush(user);
        return Map.of("id", user.getId());
    }
}
