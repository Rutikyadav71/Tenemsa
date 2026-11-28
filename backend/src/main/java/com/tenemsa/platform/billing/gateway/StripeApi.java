package com.tenemsa.platform.billing.gateway;

import com.fasterxml.jackson.databind.JsonNode;

import java.util.Map;

/** The one Stripe call Tenemsa needs: an authenticated form-encoded request. An interface so tests can replace the network. */
public interface StripeApi {
    boolean isConfigured();
    JsonNode request(String method, String path, Map<String, String> form);
}
