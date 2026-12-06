package com.placement.service;

/**
 * Outcome of an external SMS provider dispatch attempt.
 *
 * <ul>
 *   <li>{@link #SENT}: Provider confirmed delivery acceptance (2xx).</li>
 *   <li>{@link #FAILED}: Deterministic failure before/at provider (unconfigured, 4xx/5xx HTTP rejection, invalid request).</li>
 *   <li>{@link #AMBIGUOUS}: Request left the application and timed out or encountered an I/O uncertainty; SMS may have been sent.</li>
 * </ul>
 */
public enum SmsDeliveryStatus {
    SENT,
    FAILED,
    AMBIGUOUS
}
