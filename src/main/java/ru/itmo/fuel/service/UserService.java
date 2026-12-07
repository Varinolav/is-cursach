package ru.itmo.fuel.service;

import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.itmo.fuel.dto.*;
import ru.itmo.fuel.entity.AppUser;
import ru.itmo.fuel.repository.AppRoleRepository;
import ru.itmo.fuel.repository.AppUserRepository;
import ru.itmo.fuel.security.CurrentUser;

import java.util.List;

/** Учётные записи и роли (FR-01, FR-04). */
@Service
@RequiredArgsConstructor
public class UserService {
    private final AppUserRepository users;
    private final AppRoleRepository roles;
    private final PasswordEncoder passwordEncoder;

    public CurrentUserDto me(CurrentUser user) {
        return new CurrentUserDto(user.id(), user.login(), user.fullName(), user.role(), user.stationId(),
                user.depotId());
    }

    public List<RoleDto> roles() {
        return roles.findAll(Sort.by("id")).stream().map(r -> new RoleDto(r.getId(), r.getName())).toList();
    }

    public List<DriverDto> drivers() {
        return users.findActiveDrivers();
    }

    public List<UserDto> list() {
        return users.findAllDtos();
    }

    @Transactional
    public IdDto create(UserInput dto) {
        if (dto.password() == null || dto.password().length() < 6) {
            throw new BusinessException("Пароль должен содержать не менее 6 символов");
        }
        return save(new AppUser(), dto);
    }

    @Transactional
    public IdDto update(int id, UserInput dto) {
        AppUser user = users.findById(id).orElseThrow(() -> BusinessException.notFound("Пользователь"));
        return save(user, dto);
    }

    private IdDto save(AppUser user, UserInput dto) {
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
        return new IdDto(users.saveAndFlush(user).getId());
    }
}
