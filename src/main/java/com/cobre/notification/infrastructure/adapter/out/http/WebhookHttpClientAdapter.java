package com.cobre.notification.infrastructure.adapter.out.http;

import com.cobre.notification.domain.model.WebhookResult;
import com.cobre.notification.domain.port.out.WebhookClientPort;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.HexFormat;

@Slf4j
@Component
@RequiredArgsConstructor
public class WebhookHttpClientAdapter implements WebhookClientPort {

    private final WebClient webClient;

    @Value("${webhook.hmac-secret}")
    private String hmacSecret;

    @Override
    public WebhookResult send(String webhookUrl, String content) {
        try {
            String signature = computeHmac(content);

            var response = webClient.post()
                    .uri(webhookUrl)
                    .contentType(MediaType.APPLICATION_JSON)
                    .header("X-Cobre-Signature", "sha256=" + signature)
                    .bodyValue(content)
                    .retrieve()
                    .toEntity(String.class)
                    .timeout(Duration.ofSeconds(10))
                    .block();

            int statusCode = response != null ? response.getStatusCode().value() : 0;
            String responseBody = response != null ? response.getBody() : null;

            log.debug("Webhook respondio — url={} statusCode={}", webhookUrl, statusCode);
            return WebhookResult.success(statusCode, responseBody);

        } catch (WebClientResponseException ex) {
            String responseBody = ex.getResponseBodyAsString();
            Long retryAfter = extractRetryAfter(ex);

            log.warn("Webhook error HTTP — url={} statusCode={} retryAfter={}s",
                    webhookUrl, ex.getStatusCode().value(), retryAfter);

            return WebhookResult.failure(ex.getStatusCode().value(), ex.getMessage(), responseBody, retryAfter);

        } catch (Exception ex) {
            log.warn("Webhook timeout o error — url={} error={}", webhookUrl, ex.getMessage());
            return WebhookResult.failure(0, ex.getMessage(), null, null);
        }
    }

    private Long extractRetryAfter(WebClientResponseException ex) {
        try {
            var header = ex.getHeaders().getFirst("Retry-After");
            if (header != null) {
                return Long.parseLong(header.trim());
            }
        } catch (NumberFormatException e) {
            log.debug("Header Retry-After no es un numero valido, usando backoff por defecto");
        }
        return null;
    }

    private String computeHmac(String payload) {
        try {
            var mac = Mac.getInstance("HmacSHA256");
            var keySpec = new SecretKeySpec(hmacSecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
            mac.init(keySpec);
            var hmacBytes = mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hmacBytes);
        } catch (Exception e) {
            log.error("Error computando HMAC — {}", e.getMessage());
            return "";
        }
    }
}
