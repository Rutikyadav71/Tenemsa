package com.tenemsa.platform.billing.gateway;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tenemsa.platform.billing.service.BillingException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.Map;
import java.util.StringJoiner;

/** Plain HTTPS calls to Stripe's REST API with the secret key. No SDK; card details never touch us (Stripe Checkout is hosted). */
@Service
public class HttpStripeApi implements StripeApi {

    private static final String BASE = "https://api.stripe.com/v1";

    @Value("${billing.stripe.secret-key:}") private String secretKey;

    private final ObjectMapper json = new ObjectMapper();
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    @Override public boolean isConfigured() { return secretKey != null && !secretKey.isBlank(); }

    @Override
    public JsonNode request(String method, String path, Map<String, String> form) {
        if (!isConfigured()) throw new BillingException(503, "Online payments are not set up yet.");
        try {
            StringJoiner body = new StringJoiner("&");
            if (form != null) form.forEach((k, v) -> body.add(URLEncoder.encode(k, StandardCharsets.UTF_8) + "=" + URLEncoder.encode(v, StandardCharsets.UTF_8)));
            String auth = Base64.getEncoder().encodeToString((secretKey + ":").getBytes(StandardCharsets.UTF_8));
            boolean get = "GET".equals(method);
            String url = BASE + path + (get && body.length() > 0 ? "?" + body : "");
            HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(20))
                    .header("Authorization", "Basic " + auth);
            if (get) b.GET();
            else b.header("Content-Type", "application/x-www-form-urlencoded").method(method, HttpRequest.BodyPublishers.ofString(body.toString()));
            HttpResponse<String> res = http.send(b.build(), HttpResponse.BodyHandlers.ofString());
            JsonNode n = json.readTree(res.body());
            if (res.statusCode() >= 300) throw new BillingException(502, "Stripe: " + n.path("error").path("message").asText("Stripe refused the request."));
            return n;
        } catch (BillingException e) {
            throw e;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new BillingException(502, "The payment service could not be reached. Please try again.");
        } catch (Exception e) {
            throw new BillingException(502, "The payment service could not be reached. Please try again.");
        }
    }
}
