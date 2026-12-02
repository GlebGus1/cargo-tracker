package com.cargotracker.web;

import com.cargotracker.dto.publicapi.PublicBatchDto;
import com.cargotracker.service.publicapi.PublicTrackingService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Публичный эндпоинт трекинга: доступен без JWT, доступ проверяется токеном партии.
 *
 * Страница рассчитана на клиента (в том числе в браузере WeChat на телефоне),
 * поэтому ответ один, компактный и без лишних запросов.
 */
@RestController
@RequestMapping("/api/public")
@RequiredArgsConstructor
public class PublicTrackingController {

    private final PublicTrackingService publicTrackingService;

    /** GET /api/public/track/{token} — карточка партии для клиента. */
    @GetMapping("/track/{token}")
    public PublicBatchDto track(@PathVariable String token) {
        return publicTrackingService.track(token);
    }
}
