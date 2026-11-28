package com.tenemsa.platform.billing.gateway;

/**
 * A provider webhook in neutral form. {@code type} uses the subscription.* / order.paid names so every provider
 * flows through the same handler. Fields a provider does not know stay null.
 */
public record GatewayEvent(String id, String type, String subscriptionRef, String altSubscriptionRef, String orderRef,
                           String paymentId, Long amountMinor, String paymentStatus, Long currentStart, Long currentEnd,
                           Integer paidCount, String planRef) {}
