package com.cargotracker.service;

import com.cargotracker.dto.auth.AuthResponse;
import com.cargotracker.dto.auth.LoginRequest;
import com.cargotracker.dto.auth.RefreshRequest;
import com.cargotracker.dto.auth.RegisterRequest;
import com.cargotracker.dto.auth.TokenPair;
import com.cargotracker.dto.auth.UserDto;
import com.cargotracker.entity.Role;
import com.cargotracker.entity.User;
import com.cargotracker.exception.InvalidCredentialsException;
import com.cargotracker.exception.InvalidTokenException;
import com.cargotracker.exception.NotFoundException;
import com.cargotracker.exception.BusinessRuleException;
import com.cargotracker.repository.UserRepository;
import com.cargotracker.security.JwtService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.AuthenticationManager;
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
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final JwtService jwtService;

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
                .role(Role.USER)
                .build();
        User saved = userRepository.save(user);
        log.info("Зарегистрирован пользователь id={}", saved.getId());

        return toAuthResponse(jwtService.generateTokenPair(saved), saved);
    }

    public AuthResponse login(LoginRequest request) {
        Authentication authentication;
        try {
            authentication = authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(request.usernameOrEmail().trim(), request.password()));
        } catch (AuthenticationException ex) {
            throw new InvalidCredentialsException();
        }
        User user = findUserByName(authentication.getName());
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
        return toAuthResponse(jwtService.generateTokenPair(user), user);
    }

    @Transactional(readOnly = true)
    public UserDto currentUser(Long userId) {
        return UserDto.from(userRepository.findById(userId)
                .orElseThrow(() -> new NotFoundException("Пользователь не найден")));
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
