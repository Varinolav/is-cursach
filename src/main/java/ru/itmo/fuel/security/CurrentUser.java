package ru.itmo.fuel.security;

import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.Collection;
import java.util.List;

/**
 * Пользователь, вошедший в систему.
 * role — наименование роли из app_role: admin, dispatcher, station_operator, depot_operator, driver.
 */
public record CurrentUser(Integer id, String login, String passwordHash, String fullName,
                          String role, Integer stationId, Integer depotId, boolean active)
        implements UserDetails {

    public static final String ADMIN = "admin";
    public static final String DISPATCHER = "dispatcher";
    public static final String STATION_OPERATOR = "station_operator";
    public static final String DEPOT_OPERATOR = "depot_operator";
    public static final String DRIVER = "driver";

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return List.of(new SimpleGrantedAuthority("ROLE_" + role.toUpperCase()));
    }

    @Override
    public String getPassword() {
        return passwordHash;
    }

    @Override
    public String getUsername() {
        return login;
    }

    @Override
    public boolean isEnabled() {
        return active;
    }

    public boolean is(String roleName) {
        return role.equals(roleName);
    }
}
