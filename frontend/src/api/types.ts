/** Типы полностью повторяют DTO бэкенда: сущности наружу не выходят. */

export type Role = 'ADMIN' | 'USER';

export type BatchStatus =
  | 'DRAFT'
  | 'PURCHASING'
  | 'IN_TRANSIT'
  | 'RECEIVED'
  | 'CLOSED'
  | 'CANCELLED';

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
  tariffPerKgUsd: number;
  packingUsd: number;
  insuranceUsd: number;
  lengthCm?: number | null;
  widthCm?: number | null;
  heightCm?: number | null;
  cargoCostUsd: number;
  cargoCostLocal: number;
  itemsCount: number;
}

export interface CargoBoxRequestPayload {
  boxNumber: string;
  grossWeightKg: number;
  tariffPerKgUsd: number;
  packingUsd: number;
  insuranceUsd: number;
  lengthCm?: number | null;
  widthCm?: number | null;
  heightCm?: number | null;
}

export interface ApiErrorResponse {
  timestamp: string;
  status: number;
  error: string;
  message: string;
  path: string;
  fieldErrors?: Record<string, string> | null;
}
