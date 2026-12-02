package com.cargotracker.repository;

import com.cargotracker.entity.Role;
import com.cargotracker.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByUsername(String username);

    Optional<User> findByEmail(String email);

    boolean existsByUsername(String username);

    boolean existsByEmail(String email);

    /**
     * Все пользователи с заданной ролью — нужно проверке ролей при старте
     * ({@code AdminRoleInitializer}): ADMIN должен быть ровно один, из конфига.
     */
    List<User> findAllByRole(Role role);

    /** Порядок для таблицы админ-панели: сначала «свежие» учётки, затем по логину. */
    List<User> findAllByOrderByCreatedAtDescUsernameAsc();
}
