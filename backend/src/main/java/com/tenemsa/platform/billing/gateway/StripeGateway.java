package com.tenemsa.platform.billing.gateway;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tenemsa.platform.billing.model.Plan;
import com.tenemsa.platform.billing.service.BillingException;
import com.tenemsa.platform.billing.service.BillingService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Stripe behind the gateway interface. Customers pay on Stripe's hosted Checkout page (a redirect), so there is
 * no browser-side signature: Stripe's webhook, or a sync when the customer returns, activates the plan.
 * Plan changes apply at once with proration.
 */
@Component
public class StripeGateway implements PaymentGateway {

    @Value("${billing.stripe.webhook-secret:}") private String webhookSecret;
    @Value("${billing.stripe.currency:inr}") private String currency;
    @Value("${app.frontend-url:http://localhost:5173}") private String frontendUrl;

    private final StripeApi api;
    private final ObjectMapper json = new ObjectMapper();

    public StripeGateway(StripeApi api) { this.api = api; }

    @Override public String code() { return "STRIPE"; }
    @Override public String label() { return "Stripe"; }
    @Override public boolean isConfigured() { return api.isConfigured(); }
    @Override public boolean changesImmediately() { return true; }

    @Override public String planRef(Plan p) { return p.getStripePriceId(); }
    @Override public void setPlanRef(Plan p, String ref) { p.setStripePriceId(ref); }

    @Override
    public String createPlanRef(Plan p) {
        Map<String, String> f = new LinkedHashMap<>();
        f.put("currency", currency);
        f.put("unit_amount", String.valueOf(p.getPricePaise()));
        f.put("recurring[interval]", "month");
        f.put("product_data[name]", "Tenemsa " + p.getName());
        f.put("metadata[plan_code]", p.getCode());
        return api.request("POST", "/prices", f).path("id").asText();
    }

    private String base() { return frontendUrl.replaceAll("/+$", ""); }

    @Override
    public Started startSubscription(Long companyId, Plan plan, String planRef, Long trialEnd) {
        Map<String, String> f = new LinkedHashMap<>();
        f.put("mode", "subscription");
        f.put("line_items[0][price]", planRef);
        f.put("line_items[0][quantity]", "1");
        f.put("success_url", base() + "/admin/billing?paid=1");
        f.put("cancel_url", base() + "/admin/billing?cancelled=1");
        f.put("client_reference_id", String.valueOf(companyId));
        f.put("metadata[company_id]", String.valueOf(companyId));
        f.put("subscription_data[metadata][company_id]", String.valueOf(companyId));
        f.put("subscription_data[metadata][plan_code]", plan.getCode());
        if (trialEnd != null) {
            long days = Math.max(1, Math.round((trialEnd - Instant.now().getEpochSecond()) / 86_400.0));
            f.put("subscription_data[trial_period_days]", String.valueOf(days));
        }
        JsonNode s = api.request("POST", "/checkout/sessions", f);
        return new Started(s.path("id").asText(), redirect(s.path("url").asText()));
    }

    private Map<String, Object> redirect(String url) {
        Map<String, Object> c = new LinkedHashMap<>();
        c.put("mode", "REDIRECT"); c.put("gateway", code()); c.put("url", url);
        return c;
    }

    @Override
    public void changePlan(String ref, String newPlanRef) {
        JsonNode sub = api.request("GET", "/subscriptions/" + ref, null);
        String item = sub.path("items").path("data").path(0).path("id").asText("");
        if (item.isBlank()) throw new BillingException(502, "Stripe: the subscription has no item to change.");
        Map<String, String> f = new LinkedHashMap<>();
        f.put("items[0][id]", item);
        f.put("items[0][price]", newPlanRef);
        f.put("proration_behavior", "create_prorations");
        api.request("POST", "/subscriptions/" + ref, f);
    }

    @Override
    public void cancel(String ref) {
        api.request("POST", "/subscriptions/" + ref, Map.of("cancel_at_period_end", "true"));
    }

    @Override
    public Map<String, Object> fetch(String ref) {
        Map<String, Object> m = new LinkedHashMap<>();
        JsonNode sub;
        if (ref.startsWith("cs_")) {   // checkout not finished (or finished and we have not swapped the id yet)
            JsonNode s = api.request("GET", "/checkout/sessions/" + ref, null);
            String subId = s.path("subscription").asText("");
            if (subId.isBlank()) { m.put("status", "CREATED"); return m; }
            m.put("subscription_id", subId);
            sub = api.request("GET", "/subscriptions/" + subId, null);
        } else {
            sub = api.request("GET", "/subscriptions/" + ref, null);
        }
        m.put("status", mapStatus(sub));
        m.put("plan_id", sub.path("items").path("data").path(0).path("price").path("id").asText(""));
        Long cs = periodStart(sub), ce = periodEnd(sub);
        m.put("current_start", cs); m.put("current_end", ce);
        return m;
    }

    private static String mapStatus(JsonNode sub) {
        String st = sub.path("status").asText("");
        return switch (st) {
            case "active" -> "ACTIVE";
            case "trialing" -> "AUTHENTICATED";
            case "past_due" -> "PENDING";
            case "unpaid" -> "HALTED";
            case "canceled" -> "CANCELLED";
            case "incomplete_expired" -> "EXPIRED";
            default -> "CREATED";
        };
    }

    // Stripe moved the billing period from the subscription to its items in newer API versions; read either.
    private static Long periodStart(JsonNode sub) {
        JsonNode n = sub.has("current_period_start") ? sub.path("current_period_start") : sub.path("items").path("data").path(0).path("current_period_start");
        return n.isNumber() ? n.asLong() : null;
    }
    private static Long periodEnd(JsonNode sub) {
        JsonNode n = sub.has("current_period_end") ? sub.path("current_period_end") : sub.path("items").path("data").path(0).path("current_period_end");
        return n.isNumber() ? n.asLong() : null;
    }

    @Override
    public Started startTopup(Long companyId, String packCode, String packName, long amountMinor, String receipt) {
        Map<String, String> f = new LinkedHashMap<>();
        f.put("mode", "payment");
        f.put("line_items[0][price_data][currency]", currency);
        f.put("line_items[0][price_data][unit_amount]", String.valueOf(amountMinor));
        f.put("line_items[0][price_data][product_data][name]", "Tenemsa AI tokens: " + packName);
        f.put("line_items[0][quantity]", "1");
        f.put("success_url", base() + "/admin/billing?topup=1");
        f.put("cancel_url", base() + "/admin/billing?cancelled=1");
        f.put("client_reference_id", receipt);
        f.put("metadata[company_id]", String.valueOf(companyId));
        f.put("metadata[pack_code]", packCode);
        JsonNode s = api.request("POST", "/checkout/sessions", f);
        return new Started(s.path("id").asText(), redirect(s.path("url").asText()));
    }

    @Override
    public Optional<GatewayEvent> parseWebhook(String rawBody, Map<String, String> headers) {
        if (webhookSecret == null || webhookSecret.isBlank()) throw new BillingException(503, "Webhooks are not set up.");
        if (!validSignature(rawBody, headers.get("stripe-signature"))) return Optional.empty();
        try {
            JsonNode root = json.readTree(rawBody);
            String id = root.path("id").asText(null);
            String type = root.path("type").asText("");
            JsonNode o = root.path("data").path("object");
            switch (type) {
                case "checkout.session.completed" -> {
                    if ("payment".equals(o.path("mode").asText())) {
                        return Optional.of(new GatewayEvent(id, "order.paid", null, null, o.path("id").asText(), o.path("payment_intent").asText(null),
                                o.path("amount_total").asLong(), "captured", null, null, null, null));
                    }
                    boolean trial = "no_payment_required".equals(o.path("payment_status").asText());
                    return Optional.of(new GatewayEvent(id, trial ? "subscription.authenticated" : "subscription.activated", o.path("id").asText(),
                            o.path("subscription").asText(null), null, o.path("payment_intent").asText(null), null, null, null, null, null, null));
                }
                case "invoice.paid" -> {
                    long paid = o.path("amount_paid").asLong(0);
                    String sub = o.path("subscription").asText(o.path("parent").path("subscription_details").path("subscription").asText(""));
                    JsonNode period = o.path("lines").path("data").path(0).path("period");
                    if (paid <= 0) return Optional.of(ignored(id, type));   // the free trial invoice
                    return Optional.of(new GatewayEvent(id, "subscription.charged", sub, null, null, o.path("payment_intent").asText(o.path("id").asText()),
                            paid, "captured", period.path("start").isNumber() ? period.path("start").asLong() : null,
                            period.path("end").isNumber() ? period.path("end").asLong() : null, null, null));
                }
                case "invoice.payment_failed" -> {
                    String sub = o.path("subscription").asText(o.path("parent").path("subscription_details").path("subscription").asText(""));
                    return Optional.of(new GatewayEvent(id, "subscription.pending", sub, null, null, o.path("payment_intent").asText(null),
                            o.path("amount_due").asLong(), "failed", null, null, null, null));
                }
                case "customer.subscription.updated" -> {
                    String mapped = mapStatus(o);
                    String t = "PENDING".equals(mapped) ? "subscription.pending" : "HALTED".equals(mapped) ? "subscription.halted" : "subscription.updated";
                    return Optional.of(new GatewayEvent(id, t, o.path("id").asText(), null, null, null, null, null, periodStart(o), periodEnd(o), null,
                            o.path("items").path("data").path(0).path("price").path("id").asText("")));
                }
                case "customer.subscription.deleted" -> {
                    return Optional.of(new GatewayEvent(id, "subscription.cancelled", o.path("id").asText(), null, null, null, null, null, null, periodEnd(o), null, null));
                }
                default -> { return Optional.of(ignored(id, type)); }
            }
        } catch (Exception e) {
            return Optional.of(new GatewayEvent(null, "unreadable", null, null, null, null, null, null, null, null, null, null));
        }
    }

    private static GatewayEvent ignored(String id, String type) {
        return new GatewayEvent(id, "ignored:" + type, null, null, null, null, null, null, null, null, null, null);
    }

    /** Stripe-Signature: "t=timestamp,v1=hmac". The HMAC is over "timestamp.body"; deliveries older than 5 minutes are refused. */
    private boolean validSignature(String body, String header) {
        if (header == null) return false;
        String t = null; java.util.List<String> v1 = new java.util.ArrayList<>();
        for (String part : header.split(",")) {
            String[] kv = part.trim().split("=", 2);
            if (kv.length < 2) continue;
            if (kv[0].equals("t")) t = kv[1]; else if (kv[0].equals("v1")) v1.add(kv[1]);
        }
        if (t == null || v1.isEmpty()) return false;
        try {
            if (Math.abs(Instant.now().getEpochSecond() - Long.parseLong(t)) > 300) return false;
        } catch (NumberFormatException e) { return false; }
        String expected = BillingService.hmacHex(webhookSecret, t + "." + body);
        for (String s : v1) if (BillingService.constantTimeEquals(expected, s)) return true;
        return false;
    }
}
