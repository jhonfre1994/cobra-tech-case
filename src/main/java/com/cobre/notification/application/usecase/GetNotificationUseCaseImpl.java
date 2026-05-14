package com.cobre.notification.application.usecase;

import com.cobre.notification.domain.model.NotificationEvent;
import com.cobre.notification.domain.port.in.GetNotificationUseCase;
import com.cobre.notification.domain.port.out.NotificationEventRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.Optional;

@Slf4j
@Service
@RequiredArgsConstructor
public class GetNotificationUseCaseImpl implements GetNotificationUseCase {

    private final NotificationEventRepository repository;

    @Override
    public Optional<NotificationEvent> getByIdAndClientId(String id, String clientId) {
        log.info("Consultando notificacion — id={} clientId={}", id, clientId);

        var result = repository.findByIdAndClientId(id, clientId);

        if (result.isEmpty()) {
            log.info("Notificacion no encontrada — id={} clientId={}", id, clientId);
        }

        return result;
    }
}
