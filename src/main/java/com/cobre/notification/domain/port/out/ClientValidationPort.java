package com.cobre.notification.domain.port.out;

public interface ClientValidationPort {

    boolean isActiveClient(String clientId);
}
