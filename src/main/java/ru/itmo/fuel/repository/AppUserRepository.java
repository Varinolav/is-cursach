package ru.itmo.fuel.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import ru.itmo.fuel.entity.AppUser;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Пользователи. */
public interface AppUserRepository extends JpaRepository<AppUser, Integer> {
    Optional<AppUser> findByLogin(String login);

    /** Учётная запись с названием роли — для входа в систему. */
    @Query(value = """
            SELECT u.id, u.login, u.password_hash, u.full_name, r.name AS role,
                   u.station_id, u.depot_id, u.is_active
            FROM app_user u JOIN app_role r ON r.id = u.role_id
            WHERE u.login = :login""", nativeQuery = true)
    Optional<Map<String, Object>> findAccount(String login);

    @Query(value = """
            SELECT u.id, u.full_name FROM app_user u JOIN app_role r ON r.id = u.role_id
            WHERE r.name = 'driver' AND u.is_active ORDER BY u.id""", nativeQuery = true)
    List<Map<String, Object>> findActiveDrivers();

    /** Активные водители без пересекающихся рейсов в интервале. */
    @Query(value = """
            SELECT u.id FROM app_user u JOIN app_role r ON r.id = u.role_id
            WHERE r.name = 'driver' AND u.is_active
              AND NOT EXISTS (SELECT 1 FROM trip t WHERE t.driver_id = u.id AND t.status <> 'cancelled'
                              AND t.planned_start < :to AND t.planned_end > :from)
            ORDER BY u.id""", nativeQuery = true)
    List<Integer> findFreeDriverIds(OffsetDateTime from, OffsetDateTime to);

    @Query(value = """
            SELECT u.id, u.login, u.full_name, u.role_id, r.name AS role, u.station_id, u.depot_id,
                   u.is_active AS active
            FROM app_user u JOIN app_role r ON r.id = u.role_id ORDER BY u.id""", nativeQuery = true)
    List<Map<String, Object>> findAllWithRoles();
}
