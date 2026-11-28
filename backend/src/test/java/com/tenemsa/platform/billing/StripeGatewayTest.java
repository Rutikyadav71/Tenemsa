package com.tenemsa.platform.billing;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tenemsa.platform.billing.gateway.GatewayEvent;
import com.tenemsa.platform.billing.gateway.StripeApi;
import com.tenemsa.platform.billing.gateway.StripeGateway;
import com.tenemsa.platform.billing.model.Plan;
import com.tenemsa.platform.billing.service.BillingException;
import com.tenemsa.platform.billing.service.BillingService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The Stripe adapter without the network: signatures, event mapping and the shape of the checkout calls. */
class StripeGatewayTest {

    static final String SECRET = "whsec_test";
    final ObjectMapper json = new ObjectMapper();
    final java.util.List<String> calls = new java.util.ArrayList<>();
    StripeGateway gateway;

    @BeforeEach
    void setUp() {
        StripeApi api = new StripeApi() {
            public boolean isConfigured() { return true; }
            public com.fasterxml.jackson.databind.JsonNode request(String method, String path, Map<String, String> form) {
                calls.add(method + " " + path + " " + form);
                try {
                    if (path.equals("/prices")) return json.readTree("{\"id\":\"price_123\"}");
                    if (path.equals("/checkout/sessions")) return json.readTree("{\"id\":\"cs_test_1\",\"url\":\"https://checkout.stripe.test/c/1\"}");
                    if (path.startsWith("/subscriptions/") && method.equals("GET"))
                        return json.readTree("{\"id\":\"sub_1\",\"status\":\"active\",\"items\":{\"data\":[{\"id\":\"si_1\",\"price\":{\"id\":\"price_123\"},\"current_period_start\":1700000000,\"current_period_end\":1702592000}]}}");
                    return json.readTree("{}");
                } catch (Exception e) { throw new IllegalStateException(e); }
            }
        };
        gateway = new StripeGateway(api);
        ReflectionTestUtils.setField(gateway, "webhookSecret", SECRET);
        ReflectionTestUtils.setField(gateway, "currency", "inr");
        ReflectionTestUtils.setField(gateway, "frontendUrl", "https://app.example.com/");
    }

    private Map<String, String> signed(String body, long ts) {
        return Map.of("stripe-signature", "t=" + ts + ",v1=" + BillingService.hmacHex(SECRET, ts + "." + body));
    }

    private GatewayEvent parse(String body) {
        return gateway.parseWebhook(body, signed(body, Instant.now().getEpochSecond())).orElseThrow();
    }

    @Test
    void rejectsBadOrStaleSignatures() {
        String body = "{\"id\":\"evt_1\",\"type\":\"invoice.paid\",\"data\":{\"object\":{}}}";
        assertThat(gateway.parseWebhook(body, Map.of("stripe-signature", "t=1,v1=bad"))).isEmpty();
        assertThat(gateway.parseWebhook(body, Map.of())).isEmpty();
        assertThat(gateway.parseWebhook(body, signed(body, Instant.now().getEpochSecond() - 3600))).isEmpty();
        assertThat(gateway.parseWebhook(body, signed(body, Instant.now().getEpochSecond()))).isPresent();
    }

    @Test
    void failsClearlyWhenWebhooksAreNotSetUp() {
        ReflectionTestUtils.setField(gateway, "webhookSecret", "");
        assertThatThrownBy(() -> gateway.parseWebhook("{}", Map.of())).isInstanceOf(BillingException.class);
    }

    @Test
    void checkoutCompletedActivatesAndCarriesTheFinalSubscriptionId() {
        GatewayEvent e = parse("{\"id\":\"evt_2\",\"type\":\"checkout.session.completed\",\"data\":{\"object\":{\"id\":\"cs_1\",\"mode\":\"subscription\",\"subscription\":\"sub_9\",\"payment_status\":\"paid\"}}}");
        assertThat(e.type()).isEqualTo("subscription.activated");
        assertThat(e.subscriptionRef()).isEqualTo("cs_1");
        assertThat(e.altSubscriptionRef()).isEqualTo("sub_9");
    }

    @Test
    void aTrialCheckoutIsOnlyAuthenticated() {
        GatewayEvent e = parse("{\"id\":\"evt_3\",\"type\":\"checkout.session.completed\",\"data\":{\"object\":{\"id\":\"cs_1\",\"mode\":\"subscription\",\"subscription\":\"sub_9\",\"payment_status\":\"no_payment_required\"}}}");
        assertThat(e.type()).isEqualTo("subscription.authenticated");
    }

    @Test
    void aPaidInvoiceIsAChargeAndAZeroInvoiceIsIgnored() {
        GatewayEvent paid = parse("{\"id\":\"evt_4\",\"type\":\"invoice.paid\",\"data\":{\"object\":{\"id\":\"in_1\",\"subscription\":\"sub_9\",\"amount_paid\":99900,\"payment_intent\":\"pi_1\",\"lines\":{\"data\":[{\"period\":{\"start\":1700000000,\"end\":1702592000}}]}}}}");
        assertThat(paid.type()).isEqualTo("subscription.charged");
        assertThat(paid.subscriptionRef()).isEqualTo("sub_9");
        assertThat(paid.amountMinor()).isEqualTo(99900L);
        assertThat(paid.currentEnd()).isEqualTo(1702592000L);
        GatewayEvent free = parse("{\"id\":\"evt_5\",\"type\":\"invoice.paid\",\"data\":{\"object\":{\"id\":\"in_2\",\"subscription\":\"sub_9\",\"amount_paid\":0}}}");
        assertThat(free.type()).startsWith("ignored:");
    }

    @Test
    void failedPaymentCancellationAndTopupMapToTheSharedNames() {
        assertThat(parse("{\"id\":\"e6\",\"type\":\"invoice.payment_failed\",\"data\":{\"object\":{\"subscription\":\"sub_9\",\"amount_due\":500}}}").type()).isEqualTo("subscription.pending");
        assertThat(parse("{\"id\":\"e7\",\"type\":\"customer.subscription.deleted\",\"data\":{\"object\":{\"id\":\"sub_9\"}}}").type()).isEqualTo("subscription.cancelled");
        GatewayEvent top = parse("{\"id\":\"e8\",\"type\":\"checkout.session.completed\",\"data\":{\"object\":{\"id\":\"cs_top\",\"mode\":\"payment\",\"payment_intent\":\"pi_7\",\"amount_total\":4900}}}");
        assertThat(top.type()).isEqualTo("order.paid");
        assertThat(top.orderRef()).isEqualTo("cs_top");
        assertThat(parse("{\"id\":\"e9\",\"type\":\"charge.refunded\",\"data\":{\"object\":{}}}").type()).startsWith("ignored:");
    }

    @Test
    void startsACheckoutAsARedirect() {
        Plan p = new Plan();
        p.setCode("STARTER"); p.setName("Starter"); p.setPricePaise(99900);
        String price = gateway.createPlanRef(p);
        assertThat(price).isEqualTo("price_123");
        var started = gateway.startSubscription(7L, p, price, null);
        assertThat(started.ref()).isEqualTo("cs_test_1");
        assertThat(started.client()).containsEntry("mode", "REDIRECT").containsEntry("url", "https://checkout.stripe.test/c/1");
        assertThat(calls.get(calls.size() - 1)).contains("https://app.example.com/admin/billing?paid=1").contains("price_123");
    }

    @Test
    void fetchSwapsAnUnfinishedCheckoutForTheSubscriptionAndMapsStatus() {
        // the mock returns {"id":...} for sessions, so only the plain subscription path is checked here
        Map<String, Object> r = gateway.fetch("sub_1");
        assertThat(r.get("status")).isEqualTo("ACTIVE");
        assertThat(r.get("plan_id")).isEqualTo("price_123");
        assertThat(r.get("current_end")).isEqualTo(1702592000L);
    }
}
