package com.cargotracker.web;

import com.cargotracker.dto.item.BatchItemRequest;
import com.cargotracker.dto.item.BatchItemResponse;
import com.cargotracker.security.AuthUser;
import com.cargotracker.service.BatchItemService;
import com.cargotracker.service.photo.ItemPhotoService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Позиции товаров. Вложенные пути (/batches/{id}/items) привязаны к партии,
 * плоские (/items/{id}) — к самой позиции; права проверяются через партию.
 *
 * Отдельная группа /photos — загрузка фотофиксации (мultipart) и её удаление.
 */
@RestController
@RequiredArgsConstructor
public class BatchItemController {

    private final BatchItemService batchItemService;
    private final ItemPhotoService itemPhotoService;

    @GetMapping("/api/batches/{batchId}/items")
    public List<BatchItemResponse> list(@AuthenticationPrincipal AuthUser authUser,
                                        @PathVariable Long batchId) {
        return batchItemService.list(authUser.id(), batchId);
    }

    @PostMapping("/api/batches/{batchId}/items")
    public ResponseEntity<BatchItemResponse> create(@AuthenticationPrincipal AuthUser authUser,
                                                    @PathVariable Long batchId,
                                                    @Valid @RequestBody BatchItemRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(batchItemService.create(authUser.id(), batchId, request));
    }

    @PutMapping("/api/items/{itemId}")
    public BatchItemResponse update(@AuthenticationPrincipal AuthUser authUser,
                                    @PathVariable Long itemId,
                                    @Valid @RequestBody BatchItemRequest request) {
        return batchItemService.update(authUser.id(), itemId, request);
    }

    @DeleteMapping("/api/items/{itemId}")
    public ResponseEntity<Void> delete(@AuthenticationPrincipal AuthUser authUser, @PathVariable Long itemId) {
        batchItemService.delete(authUser.id(), itemId);
        return ResponseEntity.noContent().build();
    }

    /**
     * Загрузка фото позиции (фото товара / накладной / весов).
     * Принимает multipart: поле «files» (можно несколько) или «file» —
     * так удобнее подключать Ant Design Upload, который по умолчанию шлёт «file».
     */
    @PostMapping(path = "/api/items/{itemId}/photos", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public BatchItemResponse uploadPhotos(@AuthenticationPrincipal AuthUser authUser,
                                         @PathVariable Long itemId,
                                         @RequestParam(name = "files", required = false) MultipartFile[] files,
                                         @RequestParam(name = "file", required = false) MultipartFile[] single) {
        List<MultipartFile> uploaded = new ArrayList<>();
        if (files != null) {
            uploaded.addAll(Arrays.asList(files));
        }
        if (single != null) {
            uploaded.addAll(Arrays.asList(single));
        }
        return itemPhotoService.upload(authUser.id(), itemId, uploaded);
    }

    /** Удаление одного фото (?url=...) или всех фото позиции, если url не указан. */
    @DeleteMapping("/api/items/{itemId}/photos")
    public BatchItemResponse deletePhoto(@AuthenticationPrincipal AuthUser authUser,
                                         @PathVariable Long itemId,
                                         @RequestParam(name = "url", required = false) String url) {
        return itemPhotoService.deletePhoto(authUser.id(), itemId, url);
    }
}
