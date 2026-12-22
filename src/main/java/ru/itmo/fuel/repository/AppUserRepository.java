package ru.itmo.fuel.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import ru.itmo.fuel.dto.DriverDto;
import ru.itmo.fuel.dto.UserDto;
import ru.itmo.fuel.entity.AppUser;
import ru.itmo.fuel.security.CurrentUser;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

/** Пользователи. */
public interface AppUserRepository extends JpaRepository<AppUser, Integer> {

    /** Учётная запись с названием роли — для входа в систему. */
    @Query("""
            SELECT new ru.itmo.fuel.security.CurrentUser(u.id, u.login, u.passwordHash, u.fullName, r.name,
                   u.stationId, u.depotId, u.active)
            FROM AppUser u JOIN AppRole r ON r.id = u.roleId
            WHERE u.login = :login""")
    Optional<CurrentUser> findAccount(String login);

    @Query("""
            SELECT new ru.itmo.fuel.dto.DriverDto(u.id, u.fullName)
            FROM AppUser u JOIN AppRole r ON r.id = u.roleId
            WHERE r.name = 'driver' AND u.active = true ORDER BY u.id""")
    List<DriverDto> findActiveDrivers();

    /** Активные водители без пересекающихся рейсов в интервале. */
    @Query("""
            SELECT u.id FROM AppUser u JOIN AppRole r ON r.id = u.roleId
            WHERE r.name = 'driver' AND u.active = true
              AND NOT EXISTS (SELECT 1 FROM Trip t WHERE t.driverId = u.id AND t.status NOT IN ('completed', 'cancelled')
                              AND t.plannedStart < :to AND t.plannedEnd > :from)
            ORDER BY u.id""")
    List<Integer> findFreeDriverIds(OffsetDateTime from, OffsetDateTime to);

    @Query("""
            SELECT new ru.itmo.fuel.dto.UserDto(u.id, u.login, u.fullName, u.roleId, r.name, u.stationId,
                   u.depotId, u.active)
            FROM AppUser u JOIN AppRole r ON r.id = u.roleId ORDER BY u.id""")
    List<UserDto> findAllDtos();
}
