package com.cargotracker.exception;

/** Запрошенного объекта нет (или он принадлежит другому пользователю) -> HTTP 404. */
public class NotFoundException extends RuntimeException {

    public NotFoundException(String message) {
        super(message);
    }
}
