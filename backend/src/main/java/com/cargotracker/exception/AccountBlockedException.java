package com.cargotracker.exception;

/**
 * Учётная запись заблокирована администратором: вход и обновление токенов закрыты.
 * Отвечаем HTTP 403 с кодом {@code ACCOUNT_BLOCKED} — это не ошибка пароля,
 * и пользователю нужно объяснять причину отдельно.
 */
public class AccountBlockedException extends RuntimeException {

    public static final String CODE = "ACCOUNT_BLOCKED";

    public AccountBlockedException() {
        super("Учётная запись заблокирована администратором");
    }

    public String code() {
        return CODE;
    }
}
