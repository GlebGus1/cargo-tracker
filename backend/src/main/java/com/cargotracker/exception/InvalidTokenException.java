package com.cargotracker.exception;

/** Refresh-токен просрочен или подделан -> HTTP 401, фронтенд отправляет пользователя на логин. */
public class InvalidTokenException extends RuntimeException {

    public InvalidTokenException(String message) {
        super(message);
    }
}
