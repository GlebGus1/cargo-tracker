package com.cargotracker.service.storage;

/**
 * Сохранённая фотография: относительный URL для БД и фронтенда + размеры после сжатия.
 */
public record StoredPhoto(String url, int width, int height) {
}
