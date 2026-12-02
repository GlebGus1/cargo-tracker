package com.cargotracker.web;

import com.cargotracker.dto.plan.PlanInfoDto;
import com.cargotracker.service.support.AdminAccountPolicy;
import com.cargotracker.service.support.PlanAccessPolicy;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Правила тарифа для интерфейса (доступно любому вошедшему пользователю):
 * лимит партий на FREE и контакт администратора, у которого просят PRO.
 *
 * Правильнее отдавать эти значения, чем зашивать их в React: меняем конфиг —
 * подсказки на экране обновляются без пересборки фронтенда.
 */
@RestController
@RequestMapping("/api/plan")
@RequiredArgsConstructor
public class PlanController {

    private final PlanAccessPolicy planAccessPolicy;
    private final AdminAccountPolicy adminPolicy;

    @GetMapping("/info")
    public PlanInfoDto info() {
        return new PlanInfoDto(planAccessPolicy.freeBatchLimit(), adminPolicy.email());
    }
}
