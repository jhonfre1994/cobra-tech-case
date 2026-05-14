package com.cobre.notification.infrastructure.adapter.in.rest;

import com.cobre.notification.application.usecase.ReplayNotificationUseCaseImpl;
import com.cobre.notification.domain.model.DeliveryStatus;
import com.cobre.notification.domain.port.in.GetNotificationUseCase;
import com.cobre.notification.domain.port.in.QueryNotificationsUseCase;
import com.cobre.notification.domain.port.in.ReplayNotificationUseCase;
import com.cobre.notification.infrastructure.adapter.in.rest.dto.ErrorResponse;
import com.cobre.notification.infrastructure.adapter.in.rest.dto.NotificationEventResponse;
import com.cobre.notification.infrastructure.adapter.in.rest.dto.PageResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.List;

@Slf4j
@RestController
@RequestMapping("/notification_events")
@RequiredArgsConstructor
public class NotificationEventController {

    private final QueryNotificationsUseCase queryUseCase;
    private final GetNotificationUseCase getUseCase;
    private final ReplayNotificationUseCase replayUseCase;

    @GetMapping
    public ResponseEntity<PageResponse<NotificationEventResponse>> getAll(
            @RequestHeader("X-Client-Id") String clientId,
            @RequestParam(required = false) DeliveryStatus status,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {

        log.info("GET /notification_events — clientId={} status={} from={} page={} size={}",
                clientId, status, from, page, size);

        var events = queryUseCase.query(clientId, status, from, page, size);
        var total = queryUseCase.count(clientId, status, from);

        List<NotificationEventResponse> data = events.stream()
                .map(NotificationEventResponse::from)
                .toList();

        return ResponseEntity.ok(PageResponse.of(data, page, size, total));
    }

    @GetMapping("/{id}")
    public ResponseEntity<NotificationEventResponse> getById(
            @RequestHeader("X-Client-Id") String clientId,
            @PathVariable String id) {

        log.info("GET /notification_events/{} — clientId={}", id, clientId);

        return getUseCase.getByIdAndClientId(id, clientId)
                .map(NotificationEventResponse::from)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @PostMapping("/{id}/replay")
    public ResponseEntity<Void> replay(
            @RequestHeader("X-Client-Id") String clientId,
            @PathVariable String id) {

        log.info("POST /notification_events/{}/replay — clientId={}", id, clientId);

        replayUseCase.replay(id, clientId);
        return ResponseEntity.accepted().build();
    }

    @ExceptionHandler(ReplayNotificationUseCaseImpl.NotificationNotFoundException.class)
    public ResponseEntity<ErrorResponse> handleNotFound(ReplayNotificationUseCaseImpl.NotificationNotFoundException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(ErrorResponse.of(404, "Not Found", ex.getMessage()));
    }

    @ExceptionHandler(ReplayNotificationUseCaseImpl.InvalidStatusForReplayException.class)
    public ResponseEntity<ErrorResponse> handleInvalidStatus(ReplayNotificationUseCaseImpl.InvalidStatusForReplayException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(ErrorResponse.of(409, "Conflict", ex.getMessage()));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleGenericError(Exception ex) {
        log.error("Error inesperado — {}", ex.getMessage(), ex);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(ErrorResponse.of(500, "Internal Server Error", "Error interno del servidor"));
    }
}
