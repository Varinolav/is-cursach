package ru.itmo.fuel.security;

import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import ru.itmo.fuel.repository.AppUserRepository;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;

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
    public UserDetailsService userDetailsService(AppUserRepository users) {
        return login -> users.findAccount(login)
                .map(u -> new CurrentUser((Integer) u.get("id"), (String) u.get("login"),
                        (String) u.get("password_hash"), (String) u.get("full_name"), (String) u.get("role"),
                        (Integer) u.get("station_id"), (Integer) u.get("depot_id"),
                        Boolean.TRUE.equals(u.get("is_active"))))
                .orElseThrow(() -> new UsernameNotFoundException(login));
    }
}
