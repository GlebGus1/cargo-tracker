import { createContext, useCallback, useContext, useMemo, useState } from 'react';
import type { ReactNode } from 'react';
import { PlanUpgradeModal } from './PlanUpgradeModal';

interface PlanGateValue {
  /** Показать модалку «что даёт PRO и у кого его просить». */
  openProModal(): void;
}

const PlanGateContext = createContext<PlanGateValue | null>(null);

/**
 * Единая точка показа «платной» модалки.
 *
 * Отказ по тарифу (403 PRO_REQUIRED) приходит из разных мест — создание третьей
 * партии на FREE, выгрузка Excel, подсказка в таблице. Вместо шести одинаковых
 * `<Modal>` в компонентах держим один экземпляр здесь, а компоненты просто зовут
 * `openProModal()`.
 */
export function PlanGateProvider({ children }: { children: ReactNode }) {
  const [open, setOpen] = useState(false);

  const openProModal = useCallback(() => setOpen(true), []);
  const closeProModal = useCallback(() => setOpen(false), []);

  const value = useMemo<PlanGateValue>(() => ({ openProModal }), [openProModal]);

  return (
    <PlanGateContext.Provider value={value}>
      {children}
      <PlanUpgradeModal open={open} onClose={closeProModal} />
    </PlanGateContext.Provider>
  );
}

export function usePlanGate(): PlanGateValue {
  const context = useContext(PlanGateContext);
  if (!context) {
    throw new Error('usePlanGate должен вызываться внутри <PlanGateProvider>');
  }
  return context;
}
