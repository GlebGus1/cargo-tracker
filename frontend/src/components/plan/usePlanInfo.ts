import { useCallback, useEffect, useState } from 'react';
import { planApi } from '../../api/plan.api';
import type { PlanInfoDto } from '../../api/types';

/**
 * Правила тарифа с бэкенда (`GET /api/plan/info`).
 *
 * Держим их в одном хуке: модалка «что даёт PRO» и подсказка про лимит партий
 * на странице партий показывают одни и те же числа, а не два независимых
 * запроса и не «магическую двойку» в коде React.
 *
 * Ответ не критичен: если запрос упал, интерфейс просто обходится без точных чисел.
 */
export function usePlanInfo(enabled: boolean): { info: PlanInfoDto | null; reload(): void } {
  const [info, setInfo] = useState<PlanInfoDto | null>(null);

  const reload = useCallback(() => {
    void planApi
      .info()
      .then(setInfo)
      .catch(() => setInfo(null));
  }, []);

  useEffect(() => {
    if (enabled) {
      reload();
    }
  }, [enabled, reload]);

  return { info, reload };
}
