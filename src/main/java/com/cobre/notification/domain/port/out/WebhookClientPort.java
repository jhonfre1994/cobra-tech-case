package com.cobre.notification.domain.port.out;

import com.cobre.notification.domain.model.WebhookResult;

public interface WebhookClientPort {

    WebhookResult send(String webhookUrl, String content);
}
