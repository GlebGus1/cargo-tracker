package com.cargotracker.web;

import com.cargotracker.dto.item.BatchItemRequest;
import com.cargotracker.dto.item.BatchItemResponse;
import com.cargotracker.security.AuthUser;
import com.cargotracker.service.BatchItemService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Позиции товаров. Вложенные пути (/batches/{id}/items) привязаны к партии,
 * плоские (/items/{id}) — к самой позиции; права проверяются через партию.
 */
@RestController
@RequiredArgsConstructor
public class BatchItemController {

    private final BatchItemService batchItemService;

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
}
