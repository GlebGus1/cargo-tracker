package com.cargotracker.exception;

/** Нарушение бизнес-правила (дубликат номера коробки, позиция в закрытой партии) -> HTTP 400. */
public class BusinessRuleException extends RuntimeException {

    public BusinessRuleException(String message) {
        super(message);
    }
}
