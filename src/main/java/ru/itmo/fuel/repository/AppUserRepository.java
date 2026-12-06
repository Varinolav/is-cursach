package ru.itmo.fuel.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import ru.itmo.fuel.entity.AppUser;

import java.util.Optional;

public interface AppUserRepository extends JpaRepository<AppUser, Integer> {
    Optional<AppUser> findByLogin(String login);
}
