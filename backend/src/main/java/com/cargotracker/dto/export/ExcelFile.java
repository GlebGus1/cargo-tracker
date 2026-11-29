package com.cargotracker.dto.export;

/** Готовый файл для скачивания: содержимое + имя. */
public record ExcelFile(byte[] content, String fileName) {
}
