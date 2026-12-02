package com.cargotracker.service.export;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Словарь подписей для Excel-экспорта: русский (ru), английский (en), китайский (zh).
 *
 * Ключи точечные («summary.goodsCost»), чтобы один и тот же текст можно было
 * переиспользовать на разных листах. Язык выбирается query-параметром ?lang=.
 */
public final class ExcelLabels {

    public static final String RU = "ru";
    public static final String EN = "en";
    public static final String ZH = "zh";

    private static final Map<String, String> RU_DICT = dict(new String[][]{
            {"sheet.summary", "Партия"},
            {"sheet.items", "Товары"},
            {"sheet.boxes", "Коробки"},
            {"summary.batch", "Партия"},
            {"summary.status", "Статус"},
            {"summary.currency", "Локальная валюта"},
            {"summary.rateCny", "Курс CNY → мест."},
            {"summary.rateUsd", "Курс USD → мест."},
            {"summary.commission", "Комиссия байера, %"},
            {"summary.itemsCount", "Позиций товаров"},
            {"summary.boxesCount", "Карго-коробок"},
            {"summary.goodsCost", "Стоимость товара, мест."},
            {"summary.chinaShipping", "Доставка по Китаю, мест."},
            {"summary.buyerCommission", "Комиссия байера, мест."},
            {"summary.cargoCost", "Карго-доставка, мест."},
            {"summary.totalCost", "ПОЛНАЯ СЕБЕСТОИМОСТЬ, мест."},
            {"summary.netWeight", "Чистый вес, кг"},
            {"summary.grossWeight", "Вес брутто (коробки), кг"},
            {"summary.netVolume", "Объём товаров, м³"},
            {"summary.boxVolume", "Объём коробок, м³"},
            {"summary.clientCode", "Код клиента"},
            {"summary.prepayment", "Предоплата, мест."},
            {"summary.balanceDue", "Остаток к оплате, мест."},
            {"summary.packages", "Места (принято / ожидается)"},
            {"row.total", "Итого"},
            {"status.DRAFT", "Черновик"},
            {"status.PURCHASING", "Выкуп товара"},
            {"status.IN_TRANSIT", "В пути (карго)"},
            {"status.RECEIVED", "Принято на склад"},
            {"status.CLOSED", "Закрыта"},
            {"status.CANCELLED", "Отменена"},
            {"billing.BY_WEIGHT", "по весу, $/кг"},
            {"billing.BY_VOLUME", "по объёму, $/м³"},
            {"no.box", "не упакован"},
    });

    private static final Map<String, String> EN_DICT = dict(new String[][]{
            {"sheet.summary", "Batch"},
            {"sheet.items", "Items"},
            {"sheet.boxes", "Boxes"},
            {"summary.batch", "Batch"},
            {"summary.status", "Status"},
            {"summary.currency", "Local currency"},
            {"summary.rateCny", "CNY → local rate"},
            {"summary.rateUsd", "USD → local rate"},
            {"summary.commission", "Buyer commission, %"},
            {"summary.itemsCount", "Item lines"},
            {"summary.boxesCount", "Cargo boxes"},
            {"summary.goodsCost", "Goods cost, local"},
            {"summary.chinaShipping", "CN shipping, local"},
            {"summary.buyerCommission", "Buyer commission, local"},
            {"summary.cargoCost", "Cargo cost, local"},
            {"summary.totalCost", "FULL COST, local"},
            {"summary.netWeight", "Net weight, kg"},
            {"summary.grossWeight", "Gross weight (boxes), kg"},
            {"summary.netVolume", "Goods volume, m³"},
            {"summary.boxVolume", "Boxes volume, m³"},
            {"summary.clientCode", "Client code"},
            {"summary.prepayment", "Prepayment, local"},
            {"summary.balanceDue", "Balance due, local"},
            {"summary.packages", "Packages (received / expected)"},
            {"row.total", "Total"},
            {"status.DRAFT", "Draft"},
            {"status.PURCHASING", "Purchasing"},
            {"status.IN_TRANSIT", "In transit (cargo)"},
            {"status.RECEIVED", "Received at warehouse"},
            {"status.CLOSED", "Closed"},
            {"status.CANCELLED", "Cancelled"},
            {"billing.BY_WEIGHT", "by weight, $/kg"},
            {"billing.BY_VOLUME", "by volume, $/m³"},
            {"no.box", "not packed"},
    });

    private static final Map<String, String> ZH_DICT = dict(new String[][]{
            {"sheet.summary", "批次"},
            {"sheet.items", "商品"},
            {"sheet.boxes", "货箱"},
            {"summary.batch", "批次"},
            {"summary.status", "状态"},
            {"summary.currency", "本地货币"},
            {"summary.rateCny", "人民币 → 本地汇率"},
            {"summary.rateUsd", "美元 → 本地汇率"},
            {"summary.commission", "采购佣金, %"},
            {"summary.itemsCount", "商品条目数"},
            {"summary.boxesCount", "货箱数"},
            {"summary.goodsCost", "商品成本, 本地"},
            {"summary.chinaShipping", "中国运费, 本地"},
            {"summary.buyerCommission", "采购佣金, 本地"},
            {"summary.cargoCost", "货运成本, 本地"},
            {"summary.totalCost", "总成本, 本地"},
            {"summary.netWeight", "净重, 公斤"},
            {"summary.grossWeight", "毛重 (货箱), 公斤"},
            {"summary.netVolume", "商品体积, 立方米"},
            {"summary.boxVolume", "货箱体积, 立方米"},
            {"summary.clientCode", "客户编号"},
            {"summary.prepayment", "预付款, 本地"},
            {"summary.balanceDue", "待付款, 本地"},
            {"summary.packages", "件数 (已收 / 预计)"},
            {"row.total", "合计"},
            {"status.DRAFT", "草稿"},
            {"status.PURCHASING", "采购中"},
            {"status.IN_TRANSIT", "运输中 (货运)"},
            {"status.RECEIVED", "已入仓"},
            {"status.CLOSED", "已关闭"},
            {"status.CANCELLED", "已取消"},
            {"billing.BY_WEIGHT", "按重量, 美元/公斤"},
            {"billing.BY_VOLUME", "按体积, 美元/立方米"},
            {"no.box", "未装箱"},
    });

    /** Заголовки листов товаров: 19 колонок (фото, учёт мест, объём 1 шт. и объём позиции). */
    private static final Map<String, String[]> ITEM_HEADERS = Map.of(
            RU, new String[]{
                    "Фото / 照片", "Товар", "Артикул", "Коробка", "Места (принято/ожид.)", "Кол-во",
                    "Цена, CNY", "Сумма, CNY",
                    "Доставка КНР, CNY", "Вес 1 шт, кг", "Объём 1 шт, м³", "Объём позиции, м³",
                    "Трек КНР", "Товар, мест.", "Доставка КНР, мест.", "Комиссия, мест.",
                    "Карго, мест.", "Себестоимость 1 шт, мест.", "Итого позиции, мест."},
            EN, new String[]{
                    "Photo", "Product", "SKU", "Box", "Packages (recv/exp)", "Qty",
                    "Unit price, CNY", "Amount, CNY",
                    "CN shipping, CNY", "Unit weight, kg", "Unit volume, m³", "Item volume, m³",
                    "CN tracking", "Goods, local", "CN shipping, local", "Commission, local",
                    "Cargo, local", "Unit cost, local", "Item total, local"},
            ZH, new String[]{
                    "照片", "商品", "货号", "箱号", "件数 (已收/预计)", "数量",
                    "单价, 人民币", "总价, 人民币",
                    "中国运费, 人民币", "单件重量, 公斤", "单件体积, 立方米", "该商品体积, 立方米",
                    "中国物流单号", "商品成本, 本地", "中国运费, 本地", "采购佣金, 本地",
                    "货运成本, 本地", "单件成本, 本地", "商品总成本, 本地"});

    /** Заголовки листов коробок: 12 колонок (объём, плотность, тип тарификации). */
    private static final Map<String, String[]> BOX_HEADERS = Map.of(
            RU, new String[]{
                    "Коробка", "Тип тарифа", "Вес брутто, кг", "Чистый вес, кг", "Габариты, см",
                    "Объём, м³", "Плотность, кг/м³", "Тариф, $", "Упаковка, $", "Страховка, $",
                    "Доставка, $", "Доставка, мест."},
            EN, new String[]{
                    "Box", "Billing", "Gross weight, kg", "Net weight, kg", "Dimensions, cm",
                    "Volume, m³", "Density, kg/m³", "Tariff, $", "Packing, $", "Insurance, $",
                    "Freight, $", "Freight, local"},
            ZH, new String[]{
                    "箱号", "计费方式", "毛重, 公斤", "净重, 公斤", "尺寸, 厘米",
                    "体积, 立方米", "密度, 公斤/立方米", "运价, 美元", "包装费, 美元", "保险费, 美元",
                    "货运, 美元", "货运, 本地"});

    private final String lang;
    private final Map<String, String> dict;

    private ExcelLabels(String lang, Map<String, String> dict) {
        this.lang = lang;
        this.dict = dict;
    }

    /** Неизвестный или пустой код языка -> русский (привычная по умолчанию речь проекта). */
    public static ExcelLabels of(String lang) {
        String normalized = normalize(lang);
        return switch (normalized) {
            case EN -> new ExcelLabels(EN, EN_DICT);
            case ZH -> new ExcelLabels(ZH, ZH_DICT);
            default -> new ExcelLabels(RU, RU_DICT);
        };
    }

    /** Оставляем только zh / ru / en, регистр и «ru-RU» не ломают экспорт. */
    public static String normalize(String lang) {
        if (lang == null || lang.isBlank()) {
            return RU;
        }
        String code = lang.trim().toLowerCase();
        if (code.startsWith("zh")) {
            return ZH;
        }
        if (code.startsWith("en")) {
            return EN;
        }
        return RU;
    }

    public String lang() {
        return lang;
    }

    public String t(String key) {
        return dict.getOrDefault(key, key);
    }

    public String[] itemHeaders() {
        return ITEM_HEADERS.get(lang);
    }

    public String[] boxHeaders() {
        return BOX_HEADERS.get(lang);
    }

    @Override
    public String toString() {
        return "ExcelLabels[" + lang + "]";
    }

    private static Map<String, String> dict(String[][] pairs) {
        Map<String, String> map = new LinkedHashMap<>();
        for (String[] pair : pairs) {
            map.put(pair[0], pair[1]);
        }
        return Map.copyOf(map);
    }
}
