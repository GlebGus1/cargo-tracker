package com.cargotracker.exception;

/**
 * Пользователю не хватает тарифа PRO: лимит партий на FREE, экспорт в Excel и т.п.
 *
 * Отвечаем HTTP 403 с машинным кодом {@code PRO_REQUIRED}, чтобы фронтенд мог
 * не сравнивать тексты ошибок, а показать модалку «запроси PRO у администратора».
 */
public class PlanRestrictionException extends RuntimeException {

    public static final String CODE = "PRO_REQUIRED";

    public PlanRestrictionException(String message) {
        super(message);
    }

    public String code() {
        return CODE;
    }
}
