package com.cobre.notification.application.usecase;

import com.cobre.notification.domain.model.DeliveryStatus;
import com.cobre.notification.domain.model.NotificationEvent;
import com.cobre.notification.domain.port.in.QueryNotificationsUseCase;
import com.cobre.notification.domain.port.out.NotificationEventRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class QueryNotificationsUseCaseImpl implements QueryNotificationsUseCase {

    private final NotificationEventRepository repository;

    @Override
    public List<NotificationEvent> query(String clientId, DeliveryStatus status, Instant from, int page, int size) {
        log.info("Consultando notificaciones — clientId={} status={} from={} page={} size={}",
                clientId, status, from, page, size);

        var results = repository.findByClientId(clientId, status, from, page, size);

        log.info("Notificaciones encontradas — clientId={} total={}", clientId, results.size());
        return results;
    }

    @Override
    public long count(String clientId, DeliveryStatus status, Instant from) {
        return repository.countByClientId(clientId, status, from);
    }
}
