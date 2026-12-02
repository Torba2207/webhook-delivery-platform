package io.github.torba2207.webhooks.delivery;

/** Why an attempt got no HTTP response. Codes are stored instead of messages, which may contain receiver-controlled text. */
enum AttemptError {
    ENDPOINT_DISABLED,
    BLOCKED_ADDRESS,
    UNKNOWN_HOST,
    TIMEOUT,
    TLS_ERROR,
    REQUEST_FAILED
}
