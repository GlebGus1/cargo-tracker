package com.cargotracker.web;

import com.cargotracker.dto.box.CargoBoxRequest;
import com.cargotracker.dto.box.CargoBoxResponse;
import com.cargotracker.security.AuthUser;
import com.cargotracker.service.CargoBoxService;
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

/** Карго-коробки партии: создание, правка тарифов, удаление. */
@RestController
@RequiredArgsConstructor
public class CargoBoxController {

    private final CargoBoxService cargoBoxService;

    @GetMapping("/api/batches/{batchId}/boxes")
    public List<CargoBoxResponse> list(@AuthenticationPrincipal AuthUser authUser,
                                       @PathVariable Long batchId) {
        return cargoBoxService.list(authUser.id(), batchId);
    }

    @PostMapping("/api/batches/{batchId}/boxes")
    public ResponseEntity<CargoBoxResponse> create(@AuthenticationPrincipal AuthUser authUser,
                                                   @PathVariable Long batchId,
                                                   @Valid @RequestBody CargoBoxRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(cargoBoxService.create(authUser.id(), batchId, request));
    }

    @PutMapping("/api/boxes/{boxId}")
    public CargoBoxResponse update(@AuthenticationPrincipal AuthUser authUser,
                                   @PathVariable Long boxId,
                                   @Valid @RequestBody CargoBoxRequest request) {
        return cargoBoxService.update(authUser.id(), boxId, request);
    }

    @DeleteMapping("/api/boxes/{boxId}")
    public ResponseEntity<Void> delete(@AuthenticationPrincipal AuthUser authUser, @PathVariable Long boxId) {
        cargoBoxService.delete(authUser.id(), boxId);
        return ResponseEntity.noContent().build();
    }
}
