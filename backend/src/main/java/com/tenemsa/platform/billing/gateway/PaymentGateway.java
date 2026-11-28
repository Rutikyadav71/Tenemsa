package com.tenemsa.platform.billing.gateway;

import com.tenemsa.platform.billing.model.Plan;

import java.util.Map;
import java.util.Optional;

/**
 * One payment provider (Razorpay, Stripe, ...). BillingService only talks to this interface, so a new provider
 * is one more class: it creates plans, starts checkouts, changes or cancels subscriptions and turns the
 * provider's webhook into a {@link GatewayEvent}. Amounts are in the smallest currency unit (paise for INR).
 */
public interface PaymentGateway {

    /** Stable id stored on subscriptions and top-ups, e.g. RAZORPAY. */
    String code();
    /** Name shown to people, e.g. "Razorpay". */
    String label();
    boolean isConfigured();

    /** The provider's id for this plan (Razorpay plan id, Stripe price id), or null when not created yet. */
    String planRef(Plan plan);
    void setPlanRef(Plan plan, String ref);
    /** Creates the plan at the provider and returns its id. */
    String createPlanRef(Plan plan);

    /** True when a plan change applies at once (and is prorated); false when it waits for the next renewal. */
    boolean changesImmediately();

    /** Result of starting a payment: the provider's reference and what the browser needs ({@code mode} POPUP or REDIRECT). */
    record Started(String ref, Map<String, Object> client) {}

    Started startSubscription(Long companyId, Plan plan, String planRef, Long trialEndEpochSeconds);
    void changePlan(String subscriptionRef, String newPlanRef);
    void cancel(String subscriptionRef);
    /** Normalised state: status, plan_id, current_start, current_end (epoch seconds), paid_count and, when the provider swaps ids, subscription_id. */
    Map<String, Object> fetch(String subscriptionRef);

    Started startTopup(Long companyId, String packCode, String packName, long amountMinor, String receipt);

    /** Browser-side proof of payment (Razorpay only). Providers without one return false and rely on the webhook. */
    default boolean verifySubscriptionPayment(String paymentId, String subscriptionRef, String signature) { return false; }
    default boolean verifyTopupPayment(String orderRef, String paymentId, String signature) { return false; }

    /** Checks the signature and reads the event. Empty means the signature was wrong. Throws BillingException(503) if webhooks are not set up. */
    Optional<GatewayEvent> parseWebhook(String rawBody, Map<String, String> headers);
}
