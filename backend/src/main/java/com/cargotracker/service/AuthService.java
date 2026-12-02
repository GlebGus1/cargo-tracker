package com.cargotracker.service;

import com.cargotracker.dto.auth.AuthResponse;
import com.cargotracker.dto.auth.LoginRequest;
import com.cargotracker.dto.auth.RefreshRequest;
import com.cargotracker.dto.auth.RegisterRequest;
import com.cargotracker.dto.auth.TokenPair;
import com.cargotracker.dto.auth.UserDto;
import com.cargotracker.entity.Role;
import com.cargotracker.entity.User;
import com.cargotracker.entity.UserPlan;
import com.cargotracker.exception.InvalidCredentialsException;
import com.cargotracker.exception.InvalidTokenException;
import com.cargotracker.exception.NotFoundException;
import com.cargotracker.exception.BusinessRuleException;
import com.cargotracker.exception.AccountBlockedException;
import com.cargotracker.repository.UserRepository;
import com.cargotracker.security.JwtService;
import com.cargotracker.service.support.AdminAccountPolicy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import org.springframework.transaction.annotation.Transactional;

/**
 * Регистрация, вход, обновление токена.
 * Пароль никогда не сравнивается «в лоб»: есть BCrypt-хэш и AuthenticationManager,
 * который внутри использует AppUserDetailsService + PasswordEncoder.
 *
 * Тарифная модель: новый аккаунт всегда FREE (role USER, subscriptionEndsAt null).
 * ADMIN и бессрочный PRO получают только тому, чей email совпадает с app.admin.email
 * (проверяем и при регистрации, и при входе — так смена адреса в конфиге не оставляет
 * «лишних» админов, а нужный человек получает права сам).
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final JwtService jwtService;
    private final AdminAccountPolicy adminPolicy;

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        String username = request.username().trim();
        String email = request.email().trim().toLowerCase();

        if (userRepository.existsByUsername(username)) {
            throw new BusinessRuleException("Логин «" + username + "» уже занят");
        }
        if (userRepository.existsByEmail(email)) {
            throw new BusinessRuleException("Email «" + email + "» уже зарегистрирован");
        }

        User user = User.builder()
                .username(username)
                .email(email)
                .password(passwordEncoder.encode(request.password()))
                // Новому аккаунту всегда FREE: без пробного PRO и без ADMIN.
                .role(Role.USER)
                .plan(UserPlan.FREE)
                .subscriptionEndsAt(null)
                .blocked(false)
                .build();
        // Единственное исключение из правила «USER + FREE»: email из app.admin.email.
        if (adminPolicy.matches(email)) {
            adminPolicy.promote(user);
            log.info("Роль ADMIN выдана при регистрации: email {} совпал с app.admin.email", email);
        }
        User saved = userRepository.save(user);
        log.info("Зарегистрирован пользователь id={} тариф={}", saved.getId(), saved.getPlan());

        return toAuthResponse(jwtService.generateTokenPair(saved), saved);
    }

    public AuthResponse login(LoginRequest request) {
        Authentication authentication;
        try {
            authentication = authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(request.usernameOrEmail().trim(), request.password()));
        } catch (DisabledException ex) {
            // AppUserDetailsService помечает заблокированную учётку как disabled,
            // поэтому Spring Security сообщит об этом раньше, чем о пароле.
            throw new AccountBlockedException();
        } catch (AuthenticationException ex) {
            throw new InvalidCredentialsException();
        }
        User user = reconcileOnAccess(findUserByName(authentication.getName()));
        return toAuthResponse(jwtService.generateTokenPair(user), user);
    }

    @Transactional
    public AuthResponse refresh(RefreshRequest request) {
        com.cargotracker.security.AuthUser authUser;
        try {
            authUser = jwtService.readAuthUser(request.refreshToken(), JwtService.TYPE_REFRESH);
        } catch (Exception ex) {
            throw new InvalidTokenException("Refresh-токен недействителен или просрочен");
        }
        User user = userRepository.findById(authUser.id())
                .orElseThrow(() -> new NotFoundException("Пользователь для токена не найден"));
        // Обновление токена — удобная точка, чтобы не пускать дальше заблокированного
        // пользователя и вовремя выдать права адресу из app.admin.email.
        reconcileOnAccess(user);
        return toAuthResponse(jwtService.generateTokenPair(user), user);
    }

    @Transactional(readOnly = true)
    public UserDto currentUser(Long userId) {
        return UserDto.from(userRepository.findById(userId)
                .orElseThrow(() -> new NotFoundException("Пользователь не найден")));
    }

    /**
     * Сверка учётки с конфигом при входе/обновлении токена.
     * save() здесь явный, чтобы изменения точно ушли в БД: в login() транзакции нет,
     * а права должны пережить запрос.
     */
    private User reconcileOnAccess(User user) {
        if (user.isBlocked()) {
            throw new AccountBlockedException();
        }
        if (!user.isAdmin() && adminPolicy.matches(user.getEmail())) {
            adminPolicy.promote(user);
            userRepository.save(user);
            log.info("Пользователю id={} ({}) выданы роль ADMIN и бессрочный PRO при входе",
                    user.getId(), user.getEmail());
        }
        return user;
    }

    private User findUserByName(String username) {
        return userRepository.findByUsername(username)
                .orElseThrow(() -> new NotFoundException("Пользователь не найден: " + username));
    }

    private AuthResponse toAuthResponse(TokenPair pair, User user) {
        return new AuthResponse(pair.accessToken(), pair.refreshToken(), "Bearer",
                pair.accessExpiresInSeconds(), UserDto.from(user));
    }
}
