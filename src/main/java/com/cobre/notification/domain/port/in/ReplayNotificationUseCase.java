package com.cobre.notification.domain.port.in;

public interface ReplayNotificationUseCase {

    void replay(String id, String clientId);
}
