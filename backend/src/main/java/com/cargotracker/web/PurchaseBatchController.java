package com.cargotracker.web;

import com.cargotracker.dto.batch.BatchRequest;
import com.cargotracker.dto.batch.BatchResponse;
import com.cargotracker.dto.export.ExcelFile;
import com.cargotracker.security.AuthUser;
import com.cargotracker.service.ExcelExportService;
import com.cargotracker.service.PurchaseBatchService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Партии закупки: список, создание, правка, удаление и экспорт в Excel.
 * Все эндпоинты работают только с данными текущего пользователя.
 */
@RestController
@RequestMapping("/api/batches")
@RequiredArgsConstructor
public class PurchaseBatchController {

    private static final MediaType XLSX = MediaType.parseMediaType(
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");

    private final PurchaseBatchService purchaseBatchService;
    private final ExcelExportService excelExportService;

    @GetMapping
    public List<BatchResponse> list(@AuthenticationPrincipal AuthUser authUser) {
        return purchaseBatchService.list(authUser.id());
    }

    @PostMapping
    public ResponseEntity<BatchResponse> create(@AuthenticationPrincipal AuthUser authUser,
                                                @Valid @RequestBody BatchRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(purchaseBatchService.create(authUser.id(), request));
    }

    @GetMapping("/{batchId}")
    public BatchResponse get(@AuthenticationPrincipal AuthUser authUser, @PathVariable Long batchId) {
        return purchaseBatchService.get(authUser.id(), batchId);
    }

    @PutMapping("/{batchId}")
    public BatchResponse update(@AuthenticationPrincipal AuthUser authUser,
                                @PathVariable Long batchId,
                                @Valid @RequestBody BatchRequest request) {
        return purchaseBatchService.update(authUser.id(), batchId, request);
    }

    @DeleteMapping("/{batchId}")
    public ResponseEntity<Void> delete(@AuthenticationPrincipal AuthUser authUser, @PathVariable Long batchId) {
        purchaseBatchService.delete(authUser.id(), batchId);
        return ResponseEntity.noContent().build();
    }

    /**
     * Экспорт партии в .xlsx: фронтенд скачивает файл как Blob.
     * ?lang=ru|en|zh — подписи колонок и сводки на выбранном языке.
     */
    @GetMapping({"/{batchId}/export", "/{batchId}/export/excel"})
    public ResponseEntity<byte[]> export(@AuthenticationPrincipal AuthUser authUser,
                                        @PathVariable Long batchId,
                                        @RequestParam(name = "lang", required = false, defaultValue = "ru") String lang) {
        ExcelFile file = excelExportService.exportBatch(authUser.id(), batchId, lang);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(XLSX);
        // filename* (RFC 5987) нужен, чтобы китайское имя партии не превратилось в «?????».
        ContentDisposition disposition = ContentDisposition.attachment()
                .filename(file.fileName(), java.nio.charset.StandardCharsets.UTF_8)
                .build();
        headers.setContentDisposition(disposition);
        return ResponseEntity.ok().headers(headers).body(file.content());
    }
}
