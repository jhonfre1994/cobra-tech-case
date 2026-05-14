package com.cobre.notification.infrastructure.adapter.in.rest;

import com.cobre.notification.application.usecase.ReplayNotificationUseCaseImpl;
import com.cobre.notification.domain.model.DeliveryStatus;
import com.cobre.notification.domain.model.NotificationEvent;
import com.cobre.notification.domain.port.in.GetNotificationUseCase;
import com.cobre.notification.domain.port.in.QueryNotificationsUseCase;
import com.cobre.notification.domain.port.in.ReplayNotificationUseCase;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(NotificationEventController.class)
@DisplayName("NotificationEventController — Tests de integración REST")
class NotificationEventControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean private QueryNotificationsUseCase queryUseCase;
    @MockBean private GetNotificationUseCase getUseCase;
    @MockBean private ReplayNotificationUseCase replayUseCase;

    // ── GET /notification_events ──

    @Test
    @DisplayName("GET /notification_events retorna 200 con lista paginada")
    void shouldReturn200WithPagedList() throws Exception {
        var event = buildEvent("abc-123", "CLIENT001", DeliveryStatus.DELIVERED);
        when(queryUseCase.query(eq("CLIENT001"), any(), any(), eq(0), eq(20)))
                .thenReturn(List.of(event));
        when(queryUseCase.count(eq("CLIENT001"), any(), any()))
                .thenReturn(1L);

        mockMvc.perform(get("/notification_events")
                        .header("X-Client-Id", "CLIENT001")
                        .param("page", "0")
                        .param("size", "20"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").isArray())
                .andExpect(jsonPath("$.data[0].eventId").value("EVT001"))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.page").value(0));
    }

    @Test
    @DisplayName("GET /notification_events retorna 200 con lista vacía")
    void shouldReturn200WithEmptyList() throws Exception {
        when(queryUseCase.query(any(), any(), any(), anyInt(), anyInt()))
                .thenReturn(List.of());
        when(queryUseCase.count(any(), any(), any())).thenReturn(0L);

        mockMvc.perform(get("/notification_events")
                        .header("X-Client-Id", "CLIENT001"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").isArray())
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    @DisplayName("GET /notification_events filtra por status=FAILED")
    void shouldFilterByStatus() throws Exception {
        when(queryUseCase.query(eq("CLIENT001"), eq(DeliveryStatus.FAILED), any(), anyInt(), anyInt()))
                .thenReturn(List.of());
        when(queryUseCase.count(any(), any(), any())).thenReturn(0L);

        mockMvc.perform(get("/notification_events")
                        .header("X-Client-Id", "CLIENT001")
                        .param("status", "FAILED"))
                .andExpect(status().isOk());

        verify(queryUseCase).query(eq("CLIENT001"), eq(DeliveryStatus.FAILED), any(), anyInt(), anyInt());
    }

    // ── GET /notification_events/{id} ──

    @Test
    @DisplayName("GET /notification_events/{id} retorna 200 con el evento")
    void shouldReturn200WhenFound() throws Exception {
        var event = buildEvent("abc-123", "CLIENT001", DeliveryStatus.DELIVERED);
        when(getUseCase.getByIdAndClientId("abc-123", "CLIENT001"))
                .thenReturn(Optional.of(event));

        mockMvc.perform(get("/notification_events/abc-123")
                        .header("X-Client-Id", "CLIENT001"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value("abc-123"))
                .andExpect(jsonPath("$.eventId").value("EVT001"))
                .andExpect(jsonPath("$.status").value("DELIVERED"));
    }

    @Test
    @DisplayName("GET /notification_events/{id} retorna 404 cuando no existe")
    void shouldReturn404WhenNotFound() throws Exception {
        when(getUseCase.getByIdAndClientId("abc-123", "CLIENT001"))
                .thenReturn(Optional.empty());

        mockMvc.perform(get("/notification_events/abc-123")
                        .header("X-Client-Id", "CLIENT001"))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("GET /notification_events/{id} retorna 404 cuando pertenece a otro cliente — BOLA")
    void shouldReturn404WhenBelongsToAnotherClient() throws Exception {
        when(getUseCase.getByIdAndClientId("abc-123", "CLIENT002"))
                .thenReturn(Optional.empty());

        mockMvc.perform(get("/notification_events/abc-123")
                        .header("X-Client-Id", "CLIENT002"))
                .andExpect(status().isNotFound());
    }

    // ── POST /notification_events/{id}/replay ──

    @Test
    @DisplayName("POST /replay retorna 202 Accepted cuando el replay es exitoso")
    void shouldReturn202OnSuccessfulReplay() throws Exception {
        doNothing().when(replayUseCase).replay("abc-123", "CLIENT001");

        mockMvc.perform(post("/notification_events/abc-123/replay")
                        .header("X-Client-Id", "CLIENT001"))
                .andExpect(status().isAccepted());
    }

    @Test
    @DisplayName("POST /replay retorna 404 cuando la notificación no existe")
    void shouldReturn404WhenNotFoundForReplay() throws Exception {
        doThrow(new ReplayNotificationUseCaseImpl.NotificationNotFoundException("abc-123"))
                .when(replayUseCase).replay("abc-123", "CLIENT001");

        mockMvc.perform(post("/notification_events/abc-123/replay")
                        .header("X-Client-Id", "CLIENT001")
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.error").value("Not Found"));
    }

    @Test
    @DisplayName("POST /replay retorna 409 cuando status no es FAILED")
    void shouldReturn409WhenStatusNotFailed() throws Exception {
        doThrow(new ReplayNotificationUseCaseImpl.InvalidStatusForReplayException("abc-123", DeliveryStatus.DELIVERED))
                .when(replayUseCase).replay("abc-123", "CLIENT001");

        mockMvc.perform(post("/notification_events/abc-123/replay")
                        .header("X-Client-Id", "CLIENT001")
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.error").value("Conflict"));
    }

    // ── Helper ──

    private NotificationEvent buildEvent(String id, String clientId, DeliveryStatus status) {
        return NotificationEvent.builder()
                .id(id)
                .eventId("EVT001")
                .clientId(clientId)
                .eventType("credit_transfer")
                .content("Test content")
                .status(status)
                .build();
    }
}
