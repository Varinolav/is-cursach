package ru.itmo.fuel.repository;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import ru.itmo.fuel.security.CurrentUser;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Уровень хранения пользователей: вход в систему и списки с названиями ролей. */
@Repository
@RequiredArgsConstructor
public class UserDao {
    private final JdbcTemplate jdbc;

    /** Учётная запись с ролью — для проверки логина и пароля. */
    public Optional<CurrentUser> findByLogin(String login) {
        return jdbc.query("""
                        SELECT u.id, u.login, u.password_hash, u.full_name, r.name AS role,
                               u.station_id, u.depot_id, u.is_active
                        FROM app_user u JOIN app_role r ON r.id = u.role_id
                        WHERE u.login = ?""",
                (rs, i) -> new CurrentUser(rs.getInt("id"), rs.getString("login"),
                        rs.getString("password_hash"), rs.getString("full_name"), rs.getString("role"),
                        (Integer) rs.getObject("station_id"), (Integer) rs.getObject("depot_id"),
                        rs.getBoolean("is_active")),
                login).stream().findFirst();
    }

    public List<Map<String, Object>> findActiveDrivers() {
        return jdbc.queryForList("""
                SELECT u.id, u.full_name FROM app_user u JOIN app_role r ON r.id = u.role_id
                WHERE r.name = 'driver' AND u.is_active ORDER BY u.id""");
    }

    public List<Map<String, Object>> findAllWithRoles() {
        return jdbc.queryForList("""
                SELECT u.id, u.login, u.full_name, u.role_id, r.name AS role, u.station_id, u.depot_id,
                       u.is_active AS active
                FROM app_user u JOIN app_role r ON r.id = u.role_id ORDER BY u.id""");
    }
}
