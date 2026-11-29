package com.cargotracker.web;

import com.cargotracker.dto.auth.AuthResponse;
import com.cargotracker.dto.auth.LoginRequest;
import com.cargotracker.dto.auth.RefreshRequest;
import com.cargotracker.dto.auth.RegisterRequest;
import com.cargotracker.dto.auth.UserDto;
import com.cargotracker.security.AuthUser;
import com.cargotracker.service.AuthService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Вход/регистрация. Проверка пароля не «вручную», а через AuthenticationManager:
 * он использует AppUserDetailsService и BCrypt.
 */
@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;

    @PostMapping("/register")
    public ResponseEntity<AuthResponse> register(@Valid @RequestBody RegisterRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(authService.register(request));
    }

    @PostMapping("/login")
    public AuthResponse login(@Valid @RequestBody LoginRequest request) {
        return authService.login(request);
    }

    @PostMapping("/refresh")
    public AuthResponse refresh(@Valid @RequestBody RefreshRequest request) {
        return authService.refresh(request);
    }

    /** Текущий пользователь по access-токену — фронтенд проверяет сессию при загрузке. */
    @GetMapping("/me")
    public UserDto me(@AuthenticationPrincipal AuthUser authUser) {
        return authService.currentUser(authUser.id());
    }
}
