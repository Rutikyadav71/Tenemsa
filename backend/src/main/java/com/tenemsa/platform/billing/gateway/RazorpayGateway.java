package com.tenemsa.platform.billing.gateway;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tenemsa.platform.billing.model.Plan;
import com.tenemsa.platform.billing.service.BillingException;
import com.tenemsa.platform.billing.service.BillingService;
import com.tenemsa.platform.billing.service.RazorpayApi;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/** Razorpay behind the gateway interface: popup checkout, signature-verified returns, plan changes at cycle end. */
@Component
public class RazorpayGateway implements PaymentGateway {

    @Value("${billing.razorpay.key-secret:}") private String keySecret;
    @Value("${billing.razorpay.webhook-secret:}") private String webhookSecret;

    private final RazorpayApi api;
    private final ObjectMapper json = new ObjectMapper();

    public RazorpayGateway(RazorpayApi api) { this.api = api; }

    @Override public String code() { return "RAZORPAY"; }
    @Override public String label() { return "Razorpay"; }
    @Override public boolean isConfigured() { return api.isConfigured(); }
    @Override public boolean changesImmediately() { return false; }

    @Override public String planRef(Plan p) { return p.getRazorpayPlanId(); }
    @Override public void setPlanRef(Plan p, String ref) { p.setRazorpayPlanId(ref); }
    @Override public String createPlanRef(Plan p) { return api.createPlan(p.getName(), p.getDescription(), p.getPricePaise()); }

    @Override
    public Started startSubscription(Long companyId, Plan plan, String planRef, Long trialEnd) {
        Map<String, Object> created = api.createSubscription(planRef,
                Map.of("company_id", String.valueOf(companyId), "plan_code", plan.getCode()), trialEnd);
        String id = String.valueOf(created.get("id"));
        Map<String, Object> c = new LinkedHashMap<>();
        c.put("mode", "POPUP"); c.put("gateway", code());
        c.put("keyId", api.keyId()); c.put("subscriptionId", id);
        return new Started(id, c);
    }

    @Override public void changePlan(String ref, String newPlanRef) { api.updateSubscription(ref, newPlanRef, true); }
    @Override public void cancel(String ref) { api.cancelSubscription(ref, true); }
    @Override public Map<String, Object> fetch(String ref) { return api.fetchSubscription(ref); }

    @Override
    public Started startTopup(Long companyId, String packCode, String packName, long amountMinor, String receipt) {
        String orderId = api.createOrder(amountMinor, receipt, Map.of("company_id", String.valueOf(companyId), "pack_code", packCode));
        Map<String, Object> c = new LinkedHashMap<>();
        c.put("mode", "POPUP"); c.put("gateway", code());
        c.put("keyId", api.keyId()); c.put("orderId", orderId);
        return new Started(orderId, c);
    }

    @Override
    public boolean verifySubscriptionPayment(String paymentId, String subscriptionRef, String signature) {
        requireSecret();
        return BillingService.constantTimeEquals(BillingService.hmacHex(keySecret, paymentId + "|" + subscriptionRef), signature);
    }

    @Override
    public boolean verifyTopupPayment(String orderRef, String paymentId, String signature) {
        requireSecret();
        return BillingService.constantTimeEquals(BillingService.hmacHex(keySecret, orderRef + "|" + paymentId), signature);
    }

    private void requireSecret() {
        if (keySecret == null || keySecret.isBlank()) throw new BillingException(503, "Online payments are not set up yet.");
    }

    @Override
    public Optional<GatewayEvent> parseWebhook(String rawBody, Map<String, String> headers) {
        if (webhookSecret == null || webhookSecret.isBlank()) throw new BillingException(503, "Webhooks are not set up.");
        String sig = headers.get("x-razorpay-signature");
        if (sig == null || !BillingService.constantTimeEquals(BillingService.hmacHex(webhookSecret, rawBody), sig)) return Optional.empty();
        try {
            JsonNode root = json.readTree(rawBody);
            String type = root.path("event").asText("");
            JsonNode pn = root.path("payload").path("payment").path("entity");
            String paymentId = pn.isMissingNode() ? null : pn.path("id").asText(null);
            Long amount = pn.has("amount") ? pn.path("amount").asLong() : null;
            String pstatus = pn.isMissingNode() ? null : pn.path("status").asText(null);
            String id = headers.get("x-razorpay-event-id");
            if ("order.paid".equals(type)) {
                String order = root.path("payload").path("order").path("entity").path("id").asText("");
                return Optional.of(new GatewayEvent(id, type, null, null, order, paymentId, amount, pstatus, null, null, null, null));
            }
            JsonNode sn = root.path("payload").path("subscription").path("entity");
            return Optional.of(new GatewayEvent(id, type, sn.path("id").asText(""), null, null, paymentId, amount, pstatus,
                    num(sn, "current_start"), num(sn, "current_end"), sn.has("paid_count") ? sn.path("paid_count").asInt() : null,
                    sn.path("plan_id").asText("")));
        } catch (Exception e) {
            return Optional.of(new GatewayEvent(headers.get("x-razorpay-event-id"), "unreadable", null, null, null, null, null, null, null, null, null, null));
        }
    }

    private static Long num(JsonNode n, String f) { return n.has(f) && n.path(f).isNumber() ? n.path(f).asLong() : null; }
}
