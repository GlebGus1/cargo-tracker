package com.cargotracker.web;

import com.cargotracker.dto.analytics.AnalyticsSummaryDto;
import com.cargotracker.security.AuthUser;
import com.cargotracker.service.analytics.AnalyticsService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Экран аналитики: вес, объём, деньги и средние ставки по всем партиям
 * текущего пользователя (изоляция данных обеспечивает сервис).
 */
@RestController
@RequestMapping("/api/analytics")
@RequiredArgsConstructor
public class AnalyticsController {

    private final AnalyticsService analyticsService;

    /** GET /api/analytics/summary — один запрос вместо N вызовов со фронта. */
    @GetMapping("/summary")
    public AnalyticsSummaryDto summary(@AuthenticationPrincipal AuthUser authUser) {
        return analyticsService.summary(authUser.id());
    }
}
