/** Типы полностью повторяют DTO бэкенда: сущности наружу не выходят. */

export type Role = 'ADMIN' | 'USER';

/** Тариф аккаунта: оплату через интеграции мы не берём — это только статус доступа. */
export type UserPlan = 'FREE' | 'PRO_TRIAL' | 'PRO';

export type BatchStatus =
  | 'DRAFT'
  | 'PURCHASING'
  | 'IN_TRANSIT'
  | 'RECEIVED'
  | 'CLOSED'
  | 'CANCELLED';

/** Способ тарификации коробки: по весу ($/кг) или по объёму ($/м³). */
export type BillingType = 'BY_WEIGHT' | 'BY_VOLUME';

export interface UserDto {
  id: number;
  username: string;
  email: string;
  role: Role;
  plan: UserPlan;
  /**
   * До какой даты действует платный тариф (PRO / PRO_TRIAL).
   * null — тариф FREE либо бессрочная подписка (так живёт ADMIN).
   */
  subscriptionEndsAt?: string | null;
  /** Остаток дней подписки: считаем на бэкенде, чтобы часовой пояс браузера не врал. */
  planDaysLeft?: number | null;
  /** Итог, доступен ли платный функционал прямо сейчас (ADMIN — всегда true). */
  proActive: boolean;
  /** true, если учётку заблокировал администратор: вход и refresh закрыты. */
  blocked: boolean;
  createdAt: string;
}

/** Правила тарифа с бэкенда (`GET /api/plan/info`): без «магических чисел» в React. */
export interface PlanInfoDto {
  freeBatchLimit: number;
  adminContact: string;
}

/** Строка таблицы админ-панели: пользователь + количество созданных им партий. */
export interface AdminUserDto {
  user: UserDto;
  batchesCount: number;
}

/** Тело запроса на смену тарифа: FREE — сброс, PRO / PRO_TRIAL — выдача на days дней. */
export interface GrantPlanPayload {
  plan: UserPlan;
  days?: number;
  /** true — прибавить дни к остатку («+30 дней»), false — отсчитать от сегодняшнего дня. */
  extend?: boolean;
}

export interface AuthResponse {
  accessToken: string;
  refreshToken: string;
  tokenType: string;
  expiresIn: number;
  user: UserDto;
}

export interface CostSummaryDto {
  itemsCount: number;
  boxesCount: number;
  goodsCost: number;
  chinaShippingCost: number;
  buyerCommissionCost: number;
  cargoCost: number;
  totalCost: number;
  netWeightKg: number;
  grossWeightKg: number;
  /** Чистый объём всех позиций, м³. */
  netVolumeCbm: number;
  /** Суммарный объём карго-коробок партии, м³. */
  boxVolumeCbm: number;
}

export interface BatchResponse {
  id: number;
  name: string;
  status: BatchStatus;
  localCurrency: string;
  rateCnyToLocal: number;
  rateUsdToLocal: number;
  cnyToUsdRate: number;
  commissionPercent: number;
  comment?: string | null;
  clientCode?: string | null;
  /** Токен публичной страницы трекинга: фронт собирает из него /track/{token}. */
  publicTrackingToken?: string | null;
  prepaymentLocal: number;
  /** Остаток к оплате: себестоимость партии минус предоплата (не меньше нуля). */
  balanceDue: number;
  itemsCount: number;
  boxesCount: number;
  summary: CostSummaryDto;
  createdAt: string;
  updatedAt: string;
}

export interface BatchRequestPayload {
  name: string;
  status: BatchStatus;
  localCurrency: string;
  rateCnyToLocal: number;
  rateUsdToLocal: number;
  commissionPercent: number;
  comment?: string | null;
  clientCode?: string | null;
  prepaymentLocal?: number | null;
}

export interface BatchItemResponse {
  id: number;
  batchId: number;
  boxId: number | null;
  boxNumber: string | null;
  name: string;
  sku?: string | null;
  unitPriceCny: number;
  quantity: number;
  chinaShippingCny: number;
  weightKgPerUnit: number;
  netWeightKg: number;
  /** Объём одной штуки, м³ (0, если не задан). */
  unitVolumeCbm: number;
  /** unitVolumeCbm × quantity, м³. */
  netVolumeCbm: number;
  chinaTrackingNo?: string | null;
  comment?: string | null;
  costPerUnitLocal: number;
  cargoCostPerUnitLocal: number;
  totalCostLocal: number;
  /** Учёт мест по накладной: «2/5» — принято / ожидалось. */
  packagesExpected: number;
  packagesReceived: number;
  /** Относительные ссылки `/api/files/batches/{batchId}/{file}` — файлы на диске сервера. */
  photoUrls: string[];
  createdAt: string;
}

export interface BatchItemRequestPayload {
  name: string;
  sku?: string | null;
  unitPriceCny: number;
  quantity: number;
  chinaShippingCny: number;
  weightKgPerUnit: number;
  /** Необязательно: нужно для коробок с тарификацией BY_VOLUME. */
  unitVolumeCbm?: number | null;
  chinaTrackingNo?: string | null;
  comment?: string | null;
  boxId?: number | null;
  packagesExpected?: number | null;
  packagesReceived?: number | null;
}

export interface CargoBoxResponse {
  id: number;
  batchId: number;
  boxNumber: string;
  grossWeightKg: number;
  netWeightKg: number;
  /** Универсальное имя тарифа: $/кг при BY_WEIGHT, $/м³ при BY_VOLUME. */
  tariffUsd: number;
  /** Старое имя тарифа — оставлено бэкендом для обратной совместимости. */
  tariffPerKgUsd: number;
  billingType: BillingType;
  packingUsd: number;
  insuranceUsd: number;
  lengthCm?: number | null;
  widthCm?: number | null;
  heightCm?: number | null;
  /** Объём коробки, м³: посчитан из габаритов или введён вручную. */
  volumeCbm: number;
  /** grossWeightKg / volumeCbm, кг/м³ (0, если объёма нет). */
  densityKgPerCbm: number;
  /** true, если объём есть и плотность < 100 кг/м³ (груз «объёмный»). */
  bulkyCargo: boolean;
  cargoCostUsd: number;
  cargoCostLocal: number;
  itemsCount: number;
}

export interface CargoBoxRequestPayload {
  boxNumber: string;
  grossWeightKg: number;
  /** Новое имя тарифа. */
  tariffUsd?: number;
  /** Старое имя тарифа — принимаётся бэкендом. */
  tariffPerKgUsd?: number;
  billingType?: BillingType;
  packingUsd: number;
  insuranceUsd: number;
  lengthCm?: number | null;
  widthCm?: number | null;
  heightCm?: number | null;
  /** Ручной объём, м³. Игнорируется бэкендом, если заданы все три габарита. */
  volumeCbm?: number | null;
}

export interface ApiErrorResponse {
  timestamp: string;
  status: number;
  error: string;
  message: string;
  /** Машинный код ошибки: по нему и ветвимся, а не по тексту сообщения. */
  code?: string | null;
  path: string;
  fieldErrors?: Record<string, string> | null;
}

/**
 * Сводка аналитики (`GET /api/analytics/summary`).
 *
 * Суммы — в местных валютах партий: если валюты разные, суммы складываются
 * как числа, поэтому бэкенд отдаёт `currencies`, и интерфейс честно
 * предупреждает о смешивании валют.
 */
export interface AnalyticsSummary {
  batchesCount: number;
  batchesByStatus: Partial<Record<BatchStatus, number>>;
  itemsCount: number;
  boxesCount: number;
  netWeightKg: number;
  grossWeightKg: number;
  netVolumeCbm: number;
  boxVolumeCbm: number;
  goodsCost: number;
  chinaShippingCost: number;
  buyerCommissionCost: number;
  cargoCost: number;
  totalCost: number;
  prepayment: number;
  balanceDue: number;
  overpaid: number;
  cargoCostUsd: number;
  averageTariffPerKgUsd: number;
  averageCargoCostPerKgLocal: number;
  averageCargoCostPerCbmLocal: number;
  averageTotalCostPerKgLocal: number;
  packagesExpected: number;
  packagesReceived: number;
  currencies: string[];
}

/**
 * Публичная страница трекинга (`GET /api/public/track/{token}`).
 * Цен закупки, курсов валют и комиссий здесь нет намеренно.
 */
export interface PublicItem {
  name: string;
  sku: string | null;
  boxNumber: string | null;
  quantity: number;
  packagesExpected: number;
  packagesReceived: number;
  netWeightKg: number;
  netVolumeCbm: number;
  chinaTrackingNo: string | null;
  photoUrls: string[];
}

export interface PublicBox {
  boxNumber: string;
  grossWeightKg: number;
  netWeightKg: number;
  volumeCbm: number;
  /** Габариты одной строкой («60×50×40 см»). */
  dimensions: string | null;
  itemsCount: number;
}

export interface PublicTotals {
  itemsCount: number;
  boxesCount: number;
  netWeightKg: number;
  grossWeightKg: number;
  netVolumeCbm: number;
  boxVolumeCbm: number;
  packagesExpected: number;
  packagesReceived: number;
}

export interface PublicPayment {
  currency: string;
  totalCost: number;
  prepayment: number;
  balanceDue: number;
  fullyPaid: boolean;
}

export interface PublicTracking {
  batchName: string;
  clientCode: string | null;
  status: BatchStatus;
  createdAt: string;
  updatedAt: string;
  items: PublicItem[];
  boxes: PublicBox[];
  totals: PublicTotals;
  payment: PublicPayment;
}
