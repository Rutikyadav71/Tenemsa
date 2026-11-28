package com.tenemsa.platform.billing.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tenemsa.platform.billing.gateway.GatewayEvent;
import com.tenemsa.platform.billing.gateway.PaymentGateway;
import com.tenemsa.platform.billing.gateway.PaymentGateways;
import com.tenemsa.platform.billing.model.BillingEvent;
import com.tenemsa.platform.billing.model.Plan;
import com.tenemsa.platform.billing.model.Subscription;
import com.tenemsa.platform.billing.repository.BillingEventRepository;
import com.tenemsa.platform.billing.repository.PlanRepository;
import com.tenemsa.platform.billing.repository.SubscriptionRepository;
import com.tenemsa.platform.company.service.CompanyLimits;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.*;

/**
 * Plans, subscriptions and payments. The payment gateway (Razorpay, Stripe, ...) holds the card and charges it; we only
 * keep a mirror of the subscription state and change the company's plan when the gateway tells us a payment worked.
 */
@Service
public class BillingService {

    private static final Logger log = LoggerFactory.getLogger(BillingService.class);
    /** Subscriptions that still own the company's paid plan. */
    static final Set<String> LIVE = Set.of("AUTHENTICATED", "ACTIVE", "PENDING");

    @Value("${billing.grace-days:3}") private int graceDays;

    private final PlanRepository plans;
    private final SubscriptionRepository subs;
    private final BillingEventRepository events;
    private final PaymentGateways gateways;
    private final CompanyLimits limits;
    private final AiBudget budget;
    private final BillingNotifier notifier;
    private final BillingExtrasService extras;
    private final JdbcTemplate jdbc;
    private final ObjectMapper json = new ObjectMapper();

    public BillingService(PlanRepository plans, SubscriptionRepository subs, BillingEventRepository events,
                          PaymentGateways gateways, CompanyLimits limits, AiBudget budget, BillingNotifier notifier,
                          BillingExtrasService extras, JdbcTemplate jdbc) {
        this.plans = plans; this.subs = subs; this.events = events; this.gateways = gateways;
        this.limits = limits; this.budget = budget; this.notifier = notifier; this.extras = extras; this.jdbc = jdbc;
    }

    // ------------------------------------------------------------------ read

    public Map<String, Object> overview(Long companyId) {
        CompanyLimits.Limits lim = limits.of(companyId);
        Long used = budget.tokensUsedThisMonth(companyId);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("paymentsEnabled", gateways.active().isConfigured());
        m.put("gateway", Map.of("code", gateways.active().code(), "label", gateways.active().label()));
        m.put("currentPlan", lim.plan());

        Map<String, Object> usage = new LinkedHashMap<>();
        usage.put("people", limits.userCount(companyId));
        usage.put("maxPeople", lim.maxUsers());
        usage.put("aiTokensUsed", used);
        usage.put("aiTokenBudget", budget.budget(companyId));
        usage.put("aiTopupTokens", budget.topupTokens(companyId));
        usage.put("aiResetsOn", AiBudget.nextReset().toString());
        m.put("usage", usage);

        List<Map<String, Object>> list = new ArrayList<>();
        for (Plan p : plans.findAllByOrderBySortOrderAsc()) if (p.isActive()) list.add(planView(p));
        m.put("plans", list);
        m.put("trialEligible", trialEligible(companyId));
        m.put("topupPacks", extras.packs());
        m.put("topups", extras.recentTopups(companyId));

        Subscription sub = subs.findByCompanyIdOrderByCreatedAtDesc(companyId).stream()
                .filter(s -> LIVE.contains(s.getStatus()) || "CANCELLED".equals(s.getStatus()) && s.getCurrentEnd() != null && s.getCurrentEnd().isAfter(LocalDateTime.now()))
                .findFirst().orElse(null);
        if (sub != null) {
            Map<String, Object> s = new LinkedHashMap<>();
            s.put("planCode", sub.getPlanCode()); s.put("status", sub.getStatus());
            s.put("renewsOn", sub.getCurrentEnd() == null ? null : sub.getCurrentEnd().toLocalDate().toString());
            s.put("cancelAtPeriodEnd", sub.isCancelAtPeriodEnd() || "CANCELLED".equals(sub.getStatus()));
            s.put("trial", sub.isTrial());
            s.put("pendingPlanCode", sub.getPendingPlanCode());
            m.put("subscription", s);
        } else {
            m.put("subscription", null);
        }

        List<Map<String, Object>> history = new ArrayList<>();
        for (BillingEvent e : events.findByCompanyIdAndEventTypeOrderByCreatedAtDesc(companyId, "subscription.charged", PageRequest.of(0, 12))) {
            Map<String, Object> h = new LinkedHashMap<>();
            h.put("date", e.getCreatedAt().toLocalDate().toString());
            h.put("amountPaise", e.getAmountPaise());
            h.put("paymentId", e.getGatewayPaymentId());
            h.put("status", e.getStatus());
            history.add(h);
        }
        m.put("payments", history);
        return m;
    }

    public static Map<String, Object> planView(Plan p) {
        Map<String, Object> v = new LinkedHashMap<>();
        v.put("code", p.getCode()); v.put("name", p.getName()); v.put("description", p.getDescription());
        v.put("pricePaise", p.getPricePaise()); v.put("maxUsers", p.getMaxUsers());
        v.put("monthlyAiTokens", p.getMonthlyAiTokens()); v.put("maxConnections", p.getMaxConnections());
        v.put("contactOnly", p.isContactOnly());
        v.put("trialDays", p.getTrialDays());
        return v;
    }

    // ------------------------------------------------------------------ checkout

    /** Creates a subscription at the active gateway and returns what the browser needs: a popup (Razorpay) or a redirect (Stripe). */
    @Transactional
    public Map<String, Object> startCheckout(Long companyId, String planCode) {
        PaymentGateway g = gateways.active();
        if (!g.isConfigured()) throw new BillingException(503, "Online payments are not set up yet. Ask the Tenemsa team to change your plan.");
        Plan plan = plans.findById(planCode == null ? "" : planCode.trim().toUpperCase())
                .filter(Plan::isActive).orElseThrow(() -> new BillingException(404, "That plan does not exist."));
        if (plan.isContactOnly()) throw new BillingException(400, "This plan is arranged with the Tenemsa team. Please contact us.");
        if (plan.getPricePaise() <= 0) throw new BillingException(400, "The Free plan needs no payment. Cancel your subscription to move to it.");
        if (subs.existsByCompanyIdAndStatusIn(companyId, LIVE)) {
            throw new BillingException(409, "You already have a subscription. Cancel it first, then pick the new plan.");
        }
        String planRef = ensurePlanRef(g, plan);
        // One free trial per company: the card is checked now and the first charge is made when the trial ends.
        boolean trial = plan.getTrialDays() > 0 && trialEligible(companyId);
        Long startAt = trial ? Instant.now().plusSeconds(plan.getTrialDays() * 86_400L).getEpochSecond() : null;
        PaymentGateway.Started started = g.startSubscription(companyId, plan, planRef, startAt);
        Subscription s = new Subscription();
        s.setCompanyId(companyId);
        s.setPlanCode(plan.getCode());
        s.setGateway(g.code());
        s.setGatewaySubscriptionId(started.ref());
        s.setTrial(trial);
        if (trial) s.setCurrentEnd(fromEpoch(startAt));
        subs.save(s);

        Map<String, Object> out = new LinkedHashMap<>(started.client());
        out.put("planName", plan.getName());
        out.put("amountPaise", plan.getPricePaise());
        out.put("trialDays", trial ? plan.getTrialDays() : 0);
        return out;
    }

    /** The gateway's id for the plan, creating it there on first use. */
    private String ensurePlanRef(PaymentGateway g, Plan plan) {
        String ref = g.planRef(plan);
        if (ref == null || ref.isBlank()) {
            ref = g.createPlanRef(plan);
            g.setPlanRef(plan, ref);
            plans.save(plan);
        }
        return ref;
    }

    /**
     * Called by the browser after the customer pays. Razorpay signs "payment_id|subscription_id" with our
     * secret; a valid signature proves the payment is real, so the plan switches on straight away. The webhook
     * later confirms and keeps renewals in step.
     */
    @Transactional
    public void verify(Long companyId, String paymentId, String subscriptionId, String signature) {
        if (paymentId == null || subscriptionId == null || signature == null) throw new BillingException(400, "The payment details are incomplete.");
        Subscription s = subs.findByGatewaySubscriptionId(subscriptionId)
                .filter(x -> x.getCompanyId().equals(companyId))
                .orElseThrow(() -> new BillingException(404, "That subscription was not found."));
        if (!gateways.get(s.getGateway()).verifySubscriptionPayment(paymentId, subscriptionId, signature)) {
            throw new BillingException(400, "The payment could not be verified.");
        }
        if ("CREATED".equals(s.getStatus()) || "AUTHENTICATED".equals(s.getStatus())) {
            s.setCurrentStart(LocalDateTime.now());
            if (s.isTrial()) {
                s.setStatus("AUTHENTICATED");   // card accepted; nothing is charged until the trial ends (currentEnd)
            } else {
                s.setStatus("ACTIVE");
                s.setCurrentEnd(LocalDateTime.now().plusMonths(1));
                s.setPaidCount(Math.max(1, s.getPaidCount()));
            }
            subs.save(s);
            applyPlan(companyId, s.getPlanCode());
            String eid = "verify:" + paymentId;
            if (!events.existsByGatewayEventId(eid)) {
                BillingEvent e = new BillingEvent();
                e.setCompanyId(companyId); e.setGatewayEventId(eid); e.setEventType("checkout.verified");
                e.setGatewayPaymentId(paymentId); e.setStatus("OK");
                events.save(e);
            }
        }
    }

    /** Stops renewals. The plan stays until the end of the period already paid for. */
    @Transactional
    public void cancel(Long companyId) {
        Subscription s = subs.findByCompanyIdOrderByCreatedAtDesc(companyId).stream()
                .filter(x -> LIVE.contains(x.getStatus())).findFirst()
                .orElseThrow(() -> new BillingException(404, "You do not have an active subscription."));
        gateways.get(s.getGateway()).cancel(s.getGatewaySubscriptionId());
        s.setCancelAtPeriodEnd(true);
        s.setPendingPlanCode(null);
        subs.save(s);
    }

    // ------------------------------------------------------------------ webhook

    /** Gateway -> us. Returns false when the signature was wrong. Safe to deliver more than once. */
    @Transactional
    public boolean handleWebhook(String gatewayCode, String rawBody, Map<String, String> headers) {
        PaymentGateway g = gateways.get(gatewayCode);
        GatewayEvent ev = g.parseWebhook(rawBody, headers).orElse(null);
        if (ev == null) return false;
        String id = ev.id() != null && !ev.id().isBlank() ? ev.id() : "body:" + sha256(rawBody);
        if (events.existsByGatewayEventId(id)) return true;
        try {
            String type = ev.type() == null ? "" : ev.type();
            if (type.length() > 60) type = type.substring(0, 60);
            if (type.startsWith("ignored:") || "unreadable".equals(type)) {
                BillingEvent o = new BillingEvent();
                o.setGatewayEventId(id); o.setEventType(type);
                events.save(o);
                return true;
            }
            if ("order.paid".equals(type)) {   // a token top-up was paid; the browser may not have told us
                extras.markPaidFromWebhook(ev.orderRef() == null ? "" : ev.orderRef(), ev.paymentId());
                BillingEvent o = new BillingEvent();
                o.setGatewayEventId(id); o.setEventType(type);
                events.save(o);
                return true;
            }
            String ref = ev.subscriptionRef() == null ? "" : ev.subscriptionRef();
            Subscription s = subs.findByGatewaySubscriptionId(ref).orElse(null);
            if (s == null && ev.altSubscriptionRef() != null) s = subs.findByGatewaySubscriptionId(ev.altSubscriptionRef()).orElse(null);
            // Stripe can send an invoice before the checkout-completed event that tells us the subscription id: ask it to retry.
            if (s == null && "STRIPE".equals(g.code()) && !ref.isBlank()) throw new BillingException(409, "Subscription not known yet. Please retry.");
            if (s != null && ev.altSubscriptionRef() != null && !ev.altSubscriptionRef().isBlank()
                    && !ev.altSubscriptionRef().equals(s.getGatewaySubscriptionId())) {
                s.setGatewaySubscriptionId(ev.altSubscriptionRef());   // the provider's final id replaces the checkout id
            }

            BillingEvent e = new BillingEvent();
            e.setGatewayEventId(id); e.setEventType(type);
            e.setCompanyId(s == null ? null : s.getCompanyId());
            e.setGatewayPaymentId(ev.paymentId());
            if (ev.amountMinor() != null) e.setAmountPaise(ev.amountMinor());
            e.setStatus(ev.paymentStatus());
            events.save(e);
            if (s == null) return true;

            if (ev.currentStart() != null) s.setCurrentStart(fromEpoch(ev.currentStart()));
            if (ev.currentEnd() != null) s.setCurrentEnd(fromEpoch(ev.currentEnd()));
            if (ev.paidCount() != null) s.setPaidCount(ev.paidCount());
            switch (type) {
                case "subscription.authenticated" -> { if ("CREATED".equals(s.getStatus())) { s.setStatus("AUTHENTICATED"); if (s.isTrial()) applyPlan(s.getCompanyId(), s.getPlanCode()); } }
                case "subscription.activated", "subscription.charged" -> { s.setStatus("ACTIVE"); s.setTrial(false); applyPlan(s.getCompanyId(), s.getPlanCode()); }
                case "subscription.pending" -> s.setStatus("PENDING");
                case "subscription.halted" -> s.setStatus("HALTED");
                case "subscription.cancelled" -> s.setStatus("CANCELLED");
                case "subscription.completed" -> s.setStatus("COMPLETED");
                default -> { /* other events are recorded only */ }
            }
            maybeSwitchPlan(s, g, ev.planRef());
            subs.save(s);
            sendSubscriptionEmail(type, s, ev.amountMinor() == null ? 0 : ev.amountMinor(), ev.paymentId());
        } catch (BillingException e) {
            throw e;
        } catch (Exception e) {
            log.warn("Could not process a {} webhook: {}", gatewayCode, e.toString());
        }
        return true;
    }

    // ------------------------------------------------------------------ trial, plan change, emails

    /** A company gets one free trial: only if it never had a subscription that got past checkout. */
    boolean trialEligible(Long companyId) {
        return subs.findByCompanyIdOrderByCreatedAtDesc(companyId).stream().allMatch(x -> "CREATED".equals(x.getStatus()));
    }

    /**
     * Moves the company to another paid plan. Razorpay cannot change a UPI or eMandate subscription and does not
     * prorate, so there the change waits for renewal; Stripe changes at once and prorates the difference.
     */
    @Transactional
    public void changePlan(Long companyId, String planCode) {
        Subscription s = subs.findByCompanyIdOrderByCreatedAtDesc(companyId).stream()
                .filter(x -> "ACTIVE".equals(x.getStatus()) || "AUTHENTICATED".equals(x.getStatus())).findFirst()
                .orElseThrow(() -> new BillingException(404, "You do not have an active subscription to change."));
        if (s.isCancelAtPeriodEnd()) throw new BillingException(409, "Your subscription is set to end. Subscribe again once it has ended.");
        Plan plan = plans.findById(planCode == null ? "" : planCode.trim().toUpperCase())
                .filter(Plan::isActive).orElseThrow(() -> new BillingException(404, "That plan does not exist."));
        if (plan.isContactOnly() || plan.getPricePaise() <= 0) throw new BillingException(400, "You can only switch to another paid plan here.");
        if (plan.getCode().equals(s.getPlanCode())) throw new BillingException(400, "You are already on that plan.");
        PaymentGateway g = gateways.get(s.getGateway());
        String planRef = ensurePlanRef(g, plan);
        g.changePlan(s.getGatewaySubscriptionId(), planRef);
        if (g.changesImmediately()) {          // Stripe prorates and switches now
            s.setPlanCode(plan.getCode());
            s.setPendingPlanCode(null);
            applyPlan(companyId, plan.getCode());
        } else {                               // Razorpay switches at the next renewal
            s.setPendingPlanCode(plan.getCode());
        }
        subs.save(s);
    }

    /** When the gateway reports the plan it now bills and it is the one we scheduled, switch the company to it. */
    private void maybeSwitchPlan(Subscription s, PaymentGateway g, String remotePlanId) {
        if (s.getPendingPlanCode() == null || remotePlanId == null || remotePlanId.isBlank()) return;
        plans.findById(s.getPendingPlanCode()).ifPresent(p -> {
            if (remotePlanId.equals(g.planRef(p))) {
                s.setPlanCode(p.getCode());
                s.setPendingPlanCode(null);
                applyPlan(s.getCompanyId(), p.getCode());
            }
        });
    }

    private void sendSubscriptionEmail(String type, Subscription s, long amount, String paymentId) {
        String plan = plans.findById(s.getPlanCode()).map(Plan::getName).orElse(s.getPlanCode());
        switch (type) {
            case "subscription.charged" -> {
                notifier.notifyOwners(s.getCompanyId(), "Payment received", "Payment received",
                        "Thank you. We received your payment for the " + plan + " plan. This is a receipt, not a tax invoice.",
                        new String[][]{{"Plan", plan}, {"Amount", amount > 0 ? "Rs " + String.format("%.2f", amount / 100.0) : "-"},
                                {"Payment id", paymentId == null ? "-" : paymentId},
                                {"Next renewal", s.getCurrentEnd() == null ? "-" : s.getCurrentEnd().toLocalDate().toString()}});
            }
            case "subscription.pending", "subscription.halted" -> notifier.notifyOwners(s.getCompanyId(), "A payment for your plan failed", "Payment failed",
                    "We could not collect the payment for your " + plan + " plan. Please make sure the card or account can pay. If it keeps failing, your company moves to the Free plan after a few days.",
                    new String[][]{{"Plan", plan}});
            case "subscription.cancelled" -> notifier.notifyOwners(s.getCompanyId(), "Your subscription was cancelled", "Subscription cancelled",
                    "Your " + plan + " plan stays active until the end of the period you paid for, then your company moves to the Free plan.",
                    new String[][]{{"Plan", plan}, {"Active until", s.getCurrentEnd() == null ? "-" : s.getCurrentEnd().toLocalDate().toString()}});
            default -> { /* other events send no email */ }
        }
    }

    // ------------------------------------------------------------------ reconcile

    /**
     * Daily safety net: asks each gateway for the real state of every subscription we think is live (or recently ended),
     * so a webhook that was missed or arrived out of order never leaves a company on the wrong plan.
     * @return how many subscriptions were corrected
     */
    @Transactional
    public int reconcile() {
        int changed = 0;
        for (Subscription s : subs.findByStatusIn(List.of("AUTHENTICATED", "ACTIVE", "PENDING", "HALTED", "CANCELLED"))) {
            if (reconcileOne(s)) changed++;
        }
        return changed;
    }

    /** Called when a customer comes back from the gateway's page, so the plan switches even before the webhook arrives. */
    @Transactional
    public Map<String, Object> sync(Long companyId) {
        for (Subscription s : subs.findByCompanyIdOrderByCreatedAtDesc(companyId)) {
            if (Set.of("CREATED", "AUTHENTICATED", "ACTIVE", "PENDING").contains(s.getStatus())) {
                try { reconcileOne(s); } catch (BillingException ignored) { /* the webhook will catch up */ }
            }
        }
        return overview(companyId);
    }

    private boolean reconcileOne(Subscription s) {
        PaymentGateway g = gateways.get(s.getGateway());
        if (!g.isConfigured()) return false;
        Map<String, Object> r;
        try { r = g.fetch(s.getGatewaySubscriptionId()); }
        catch (BillingException e) { return false; }          // try again tomorrow; never guess
        boolean touched = false;
        if (r.get("subscription_id") instanceof String sid && !sid.isBlank() && !sid.equals(s.getGatewaySubscriptionId())) {
            s.setGatewaySubscriptionId(sid); touched = true;
        }
        String theirs = String.valueOf(r.get("status")).toUpperCase();
        if (Set.of("AUTHENTICATED", "ACTIVE", "PENDING", "HALTED", "CANCELLED", "COMPLETED", "EXPIRED").contains(theirs) && !theirs.equals(s.getStatus())) {
            s.setStatus(theirs); touched = true;
        }
        if (r.get("current_start") instanceof Number n) s.setCurrentStart(fromEpoch(n.longValue()));
        if (r.get("current_end") instanceof Number n) { LocalDateTime e = fromEpoch(n.longValue()); if (!e.equals(s.getCurrentEnd())) touched = true; s.setCurrentEnd(e); }
        if (r.get("paid_count") instanceof Number n) s.setPaidCount(n.intValue());
        if ("ACTIVE".equals(s.getStatus())) {
            s.setTrial(false);
            maybeSwitchPlan(s, g, String.valueOf(r.getOrDefault("plan_id", "")));
            applyPlan(s.getCompanyId(), s.getPlanCode());
        } else if ("AUTHENTICATED".equals(s.getStatus()) && s.isTrial()) {
            applyPlan(s.getCompanyId(), s.getPlanCode());
        }
        subs.save(s);
        return touched;
    }

    // ------------------------------------------------------------------ plan changes

    void applyPlan(Long companyId, String planCode) {
        jdbc.update("UPDATE companies SET plan = ? WHERE id = ?", planCode, companyId);
    }

    /** Daily job: companies whose paid time has run out (plus the grace days) go back to Free. */
    @Transactional
    public int downgradeExpired() {
        int n = 0;
        LocalDateTime cutoff = LocalDateTime.now().minusDays(graceDays);
        for (Subscription s : subs.findByStatusIn(List.of("CANCELLED", "HALTED", "COMPLETED"))) {
            if (s.getCurrentEnd() == null || s.getCurrentEnd().isAfter(cutoff)) continue;
            String current = jdbc.queryForObject("SELECT plan FROM companies WHERE id = ?", String.class, s.getCompanyId());
            if (s.getPlanCode().equals(current)) { applyPlan(s.getCompanyId(), "FREE"); n++; }
            s.setStatus("EXPIRED");
            subs.save(s);
        }
        return n;
    }

    // ------------------------------------------------------------------ crypto

    public static String hmacHex(String secret, String data) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(data.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    public static boolean constantTimeEquals(String a, String b) {
        return MessageDigest.isEqual(a.getBytes(StandardCharsets.UTF_8), b.getBytes(StandardCharsets.UTF_8));
    }

    private static String sha256(String s) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) { throw new IllegalStateException(e); }
    }

    private static LocalDateTime fromEpoch(long seconds) {
        return LocalDateTime.ofInstant(Instant.ofEpochSecond(seconds), ZoneId.systemDefault());
    }
}
