package com.cargotracker.web;

import com.cargotracker.dto.auth.AuthResponse;
import com.cargotracker.dto.auth.UserDto;
import com.cargotracker.exception.BusinessRuleException;
import com.cargotracker.exception.InvalidCredentialsException;
import com.cargotracker.exception.InvalidTokenException;
import com.cargotracker.security.AuthUser;
import com.cargotracker.entity.Role;
import com.cargotracker.entity.UserPlan;
import com.cargotracker.exception.GlobalExceptionHandler;
import com.cargotracker.service.AuthService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Unit-тест контроллера авторизации: сервис замещён моком Mockito,
 * поэтому MySQL для запуска тестов не нужен. Проверяем коды ответов и JSON.
 */
@ExtendWith(MockitoExtension.class)
class AuthControllerTest {

    @Mock
    private AuthService authService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        AuthController controller = new AuthController(authService);
        mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalExceptionHandler())
                .setCustomArgumentResolvers(new AuthenticationPrincipalArgumentResolver())
                .build();
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("POST /api/auth/register отдаёт 201 и пару токенов")
    void registerReturnsCreatedWithTokens() throws Exception {
        when(authService.register(any())).thenReturn(authResponse());

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"ivan","email":"ivan@mail.ru","password":"secret123"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.accessToken").value("access-token"))
                .andExpect(jsonPath("$.refreshToken").value("refresh-token"))
                .andExpect(jsonPath("$.user.username").value("ivan"))
                .andExpect(jsonPath("$.user.role").value("USER"));
    }

    @Test
    @DisplayName("Регистрация с занятым логином -> 400 с понятным сообщением")
    void registerDuplicateLogin() throws Exception {
        when(authService.register(any())).thenThrow(new BusinessRuleException("Логин «ivan» уже занят"));

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"ivan","email":"ivan@mail.ru","password":"secret123"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Логин «ivan» уже занят"));
    }

    @Test
    @DisplayName("Пустой логин и короткий пароль -> 422 и список ошибок по полям")
    void registerValidationFailure() throws Exception {
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"","email":"не-почта","password":"123"}
                                """))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.fieldErrors.username").exists())
                .andExpect(jsonPath("$.fieldErrors.email").exists())
                .andExpect(jsonPath("$.fieldErrors.password").exists());

        verify(authService, org.mockito.Mockito.never()).register(any());
    }

    @Test
    @DisplayName("POST /api/auth/login: успешный вход возвращает UserDto без пароля")
    void loginSuccess() throws Exception {
        when(authService.login(any())).thenReturn(authResponse());

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"usernameOrEmail":"ivan","password":"secret123"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.email").value("ivan@mail.ru"))
                .andExpect(jsonPath("$.user.password").doesNotExist());
    }

    @Test
    @DisplayName("Неверный пароль -> 401, без деталей о том, чего не хватает")
    void loginWithBadPassword() throws Exception {
        when(authService.login(any())).thenThrow(new InvalidCredentialsException());

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"usernameOrEmail":"ivan","password":"wrong"}
                                """))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Неверный логин или пароль"));
    }

    @Test
    @DisplayName("Просроченный refresh-токен -> 401 (фронт уйдёт на экран логина)")
    void refreshWithExpiredToken() throws Exception {
        when(authService.refresh(any())).thenThrow(new InvalidTokenException("Refresh-токен недействителен"));

        mockMvc.perform(post("/api/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"refreshToken":"old-token"}
                                """))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("GET /api/auth/me берёт id пользователя из SecurityContext")
    void meReturnsCurrentUser() throws Exception {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                new AuthUser(7L, "ivan", Role.USER), null,
                List.of(new SimpleGrantedAuthority("ROLE_USER"))));
        when(authService.currentUser(eq(7L))).thenReturn(new UserDto(7L, "ivan", "ivan@mail.ru",
                Role.USER, UserPlan.PRO, LocalDateTime.now(ZoneOffset.UTC).plusDays(30), 30L,
                true, false, Instant.now()));

        mockMvc.perform(get("/api/auth/me"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(7))
                .andExpect(jsonPath("$.username").value("ivan"))
                // Новые поля тарифа: фронт по proActive рисует бейдж «PRO (до …)».
                .andExpect(jsonPath("$.plan").value("PRO"))
                .andExpect(jsonPath("$.proActive").value(true))
                .andExpect(jsonPath("$.blocked").value(false));
    }

    private AuthResponse authResponse() {
        return new AuthResponse("access-token", "refresh-token", "Bearer", 900L,
                new UserDto(1L, "ivan", "ivan@mail.ru", Role.USER, UserPlan.FREE,
                        null, null, false, false, Instant.now()));
    }
}
