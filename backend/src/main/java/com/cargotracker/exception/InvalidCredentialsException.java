package com.cargotracker.exception;

/** Неверный логин/пароль -> HTTP 401, без уточнения, чего именно не хватает. */
public class InvalidCredentialsException extends RuntimeException {

    public InvalidCredentialsException() {
        super("Неверный логин или пароль");
    }
}
