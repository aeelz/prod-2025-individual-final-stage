package com.halcyon.platform.event.controller;

import com.halcyon.platform.event.dto.request.EventBatchRequest;
import com.halcyon.platform.event.dto.response.EventBatchResponse;
import com.halcyon.platform.event.service.EventService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/events")
@RequiredArgsConstructor
@Tag(name = "Runtime / Events", description = "SDK-эндпоинт для пакетной отправки событий")
public class EventController {

    private final EventService eventService;

    @Operation(
            summary = "Отправить пакет событий",
            description = "Принимает пакет событий и сохраняет их. Идемпотентен по eventId: "
                    + "повторная отправка события с тем же eventId игнорируется.")
    @ApiResponse(responseCode = "200", description = "Пакет успешно обработан")
    @ApiResponse(responseCode = "400", description = "Ошибка валидации запроса")
    @PostMapping
    public ResponseEntity<EventBatchResponse> ingest(@Valid @RequestBody EventBatchRequest request) {
        EventBatchResponse response = eventService.ingestBatch(request);
        return ResponseEntity.ok(response);
    }
}
