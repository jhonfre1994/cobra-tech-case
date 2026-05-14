package com.cobre.notification.domain.port.out;

public interface WebhookClientPort {

    WebhookResult send(String webhookUrl, String payload);

    record WebhookResult(boolean success, int statusCode, String errorMessage, String responseBody, Long retryAfterSeconds) {

        public static WebhookResult success(int statusCode, String responseBody) {
            return new WebhookResult(true, statusCode, null, responseBody, null);
        }

        public static WebhookResult failure(int statusCode, String errorMessage, String responseBody, Long retryAfterSeconds) {
            return new WebhookResult(false, statusCode, errorMessage, responseBody, retryAfterSeconds);
        }

        public boolean isRecoverable() {
            return statusCode == 429
                    || statusCode >= 500
                    || statusCode == 0;
        }

        public boolean hasRetryAfter() {
            return retryAfterSeconds != null && retryAfterSeconds > 0;
        }
    }
}
