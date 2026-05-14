package com.cobre.notification.infrastructure.adapter.out.sdk;

import com.cobre.notification.domain.port.out.ClientValidationPort;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class ClientValidationSdkAdapter implements ClientValidationPort {

    @Override
    public boolean isActiveClient(String clientId) {
        // Mock del Client SDK — en produccion se integraria con el SDK real de Cobre
        log.debug("Validando cliente — clientId={} (mock: siempre activo)", clientId);
        return true;
    }
}
