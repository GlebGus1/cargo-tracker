package com.cargotracker.service.publicapi;

import com.cargotracker.dto.batch.CostSummaryDto;
import com.cargotracker.dto.publicapi.PublicBatchDto;
import com.cargotracker.dto.publicapi.PublicBoxDto;
import com.cargotracker.dto.publicapi.PublicItemDto;
import com.cargotracker.dto.publicapi.PublicPaymentDto;
import com.cargotracker.dto.publicapi.PublicTotalsDto;
import com.cargotracker.entity.BatchItem;
import com.cargotracker.entity.CargoBox;
import com.cargotracker.entity.PurchaseBatch;
import com.cargotracker.exception.NotFoundException;
import com.cargotracker.repository.BatchItemRepository;
import com.cargotracker.repository.CargoBoxRepository;
import com.cargotracker.repository.PurchaseBatchRepository;
import com.cargotracker.service.CostCalculationService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * Публичный трекинг партии по токену — эндпоинт без авторизации.
 *
 * Безопасность держится на двух вещах:
 * 1) токен — случайный UUID (32 hex-символа), его нельзя перебрать;
 * 2) наружу собирается отдельный DTO: ни пользователя, ни курсов,
 *    ни закупочных цен в юанях в нём просто нет.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PublicTrackingService {

    private static final int MIN_TOKEN_LENGTH = 16;

    private final PurchaseBatchRepository purchaseBatchRepository;
    private final BatchItemRepository batchItemRepository;
    private final CargoBoxRepository cargoBoxRepository;
    private final CostCalculationService costCalculationService;

    /** Возвращает «витрину» партии для клиента. Неверный токен -> 404, без подсказок. */
    public PublicBatchDto track(String token) {
        String normalized = token == null ? "" : token.trim();
        if (normalized.length() < MIN_TOKEN_LENGTH) {
            throw new NotFoundException("Ссылка трекинга не найдена");
        }
        PurchaseBatch batch = purchaseBatchRepository.findByPublicTrackingToken(normalized)
                .orElseThrow(() -> new NotFoundException("Ссылка трекинга не найдена"));

        Long batchId = batch.getId();
        List<BatchItem> items = batchItemRepository.findAllByBatchId(batchId);
        List<CargoBox> boxes = cargoBoxRepository.findByBatchIdOrderByIdAsc(batchId);
        CostSummaryDto summary = costCalculationService.summaryOf(batchId);
        Map<Long, Long> itemsPerBox = countItemsPerBox(items);

        List<PublicItemDto> itemDtos = items.stream().map(this::toPublicItem).toList();
        List<PublicBoxDto> boxDtos = boxes.stream()
                .map(box -> toPublicBox(box, itemsPerBox.getOrDefault(box.getId(), 0L)))
                .toList();

        return new PublicBatchDto(batch.getName(), batch.getClientCode(), batch.getStatus(),
                batch.getCreatedAt(), batch.getUpdatedAt(),
                itemDtos, boxDtos,
                toTotals(items, boxes, summary), toPayment(batch, summary));
    }

    private PublicItemDto toPublicItem(BatchItem item) {
        BigDecimal quantity = BigDecimal.valueOf(item.getQuantity());
        BigDecimal netWeight = item.getWeightKgPerUnit().multiply(quantity).setScale(3, RoundingMode.HALF_UP);
        BigDecimal unitVolume = item.getUnitVolumeCbm() == null ? BigDecimal.ZERO : item.getUnitVolumeCbm();
        BigDecimal netVolume = unitVolume.multiply(quantity).setScale(6, RoundingMode.HALF_UP);
        return new PublicItemDto(
                item.getName(), item.getSku(),
                item.getBox() == null ? null : item.getBox().getBoxNumber(),
                item.getQuantity(),
                intOrZero(item.getPackagesExpected()), intOrZero(item.getPackagesReceived()),
                netWeight, netVolume, item.getChinaTrackingNo(),
                item.getPhotoUrls() == null ? List.of() : List.copyOf(item.getPhotoUrls()));
    }

    private PublicBoxDto toPublicBox(CargoBox box, long itemsCount) {
        return new PublicBoxDto(box.getBoxNumber(), box.getGrossWeightKg(), box.getNetWeightKg(),
                box.getVolumeCbm(), dimensionsText(box), (int) itemsCount);
    }

    private PublicTotalsDto toTotals(List<BatchItem> items, List<CargoBox> boxes, CostSummaryDto summary) {
        int expected = items.stream().mapToInt(item -> intOrZero(item.getPackagesExpected())).sum();
        int received = items.stream().mapToInt(item -> intOrZero(item.getPackagesReceived())).sum();
        return new PublicTotalsDto(items.size(), boxes.size(),
                summary.netWeightKg(), summary.grossWeightKg(), summary.netVolumeCbm(), summary.boxVolumeCbm(),
                expected, received);
    }

    private PublicPaymentDto toPayment(PurchaseBatch batch, CostSummaryDto summary) {
        BigDecimal prepayment = batch.getPrepaymentLocal() == null ? BigDecimal.ZERO : batch.getPrepaymentLocal();
        BigDecimal total = summary.totalCost() == null ? BigDecimal.ZERO : summary.totalCost();
        BigDecimal balance = total.subtract(prepayment).max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
        return new PublicPaymentDto(batch.getLocalCurrency(), total.setScale(2, RoundingMode.HALF_UP),
                prepayment.setScale(2, RoundingMode.HALF_UP), balance, balance.signum() == 0);
    }

    private Map<Long, Long> countItemsPerBox(List<BatchItem> items) {
        return items.stream()
                .filter(item -> item.getBox() != null)
                .collect(Collectors.groupingBy(item -> item.getBox().getId(), Collectors.counting()));
    }

    /** Габариты одной строкой: «60×50×40 см»; «—», если коробку не измерили. */
    private String dimensionsText(CargoBox box) {
        if (!box.hasAllDimensions()) {
            return "—";
        }
        return plain(box.getLengthCm()) + "×" + plain(box.getWidthCm()) + "×" + plain(box.getHeightCm()) + " см";
    }

    private String plain(BigDecimal value) {
        return Objects.requireNonNullElse(value, BigDecimal.ZERO).stripTrailingZeros().toPlainString();
    }

    private int intOrZero(Integer value) {
        return value == null ? 0 : value;
    }
}
