package ru.itmo.fuel.security;

import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;

import java.util.List;

/**
 * Аутентификация по логину и паролю (HTTP Basic), пароли хранятся как хеши BCrypt (NFR-05).
 * Все запросы /api/** требуют входа (FR-01); права на операции проверяются аннотациями
 * {@code @PreAuthorize} в контроллерах и проверками принадлежности объектов в сервисах (FR-02).
 */
@Configuration
@EnableMethodSecurity
public class SecurityConfig {

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http.csrf(csrf -> csrf.disable())
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/api/**").authenticated()
                        .anyRequest().permitAll())
                // 401 без заголовка WWW-Authenticate, чтобы браузер не показывал своё окно входа
                .httpBasic(basic -> basic.authenticationEntryPoint(
                        (request, response, e) -> response.sendError(HttpServletResponse.SC_UNAUTHORIZED)));
        return http.build();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public UserDetailsService userDetailsService(JdbcTemplate jdbc) {
        return login -> {
            List<CurrentUser> users = jdbc.query("""
                            SELECT u.id, u.login, u.password_hash, u.full_name, r.name AS role,
                                   u.station_id, u.depot_id, u.is_active
                            FROM app_user u JOIN app_role r ON r.id = u.role_id
                            WHERE u.login = ?""",
                    (rs, i) -> new CurrentUser(rs.getInt("id"), rs.getString("login"),
                            rs.getString("password_hash"), rs.getString("full_name"), rs.getString("role"),
                            (Integer) rs.getObject("station_id"), (Integer) rs.getObject("depot_id"),
                            rs.getBoolean("is_active")),
                    login);
            if (users.isEmpty()) {
                throw new UsernameNotFoundException(login);
            }
            return users.get(0);
        };
    }
}
