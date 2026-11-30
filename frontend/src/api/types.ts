/** Типы полностью повторяют DTO бэкенда: сущности наружу не выходят. */

export type Role = 'ADMIN' | 'USER';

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
  createdAt: string;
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
  path: string;
  fieldErrors?: Record<string, string> | null;
}
