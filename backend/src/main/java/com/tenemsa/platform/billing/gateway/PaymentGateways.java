package com.tenemsa.platform.billing.gateway;

import com.tenemsa.platform.billing.service.BillingException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.*;

/** Finds gateways by code and knows which one new payments use. The Tenemsa team switches it in the console. */
@Component
public class PaymentGateways {

    static final String KEY = "active_gateway";

    @Value("${billing.gateway:RAZORPAY}") private String defaultCode;

    private final Map<String, PaymentGateway> byCode = new LinkedHashMap<>();
    private final PaymentSettingRepository settings;

    public PaymentGateways(List<PaymentGateway> all, PaymentSettingRepository settings) {
        for (PaymentGateway g : all) byCode.put(g.code(), g);
        this.settings = settings;
    }

    public PaymentGateway get(String code) {
        PaymentGateway g = code == null ? null : byCode.get(code.toUpperCase());
        if (g == null) throw new BillingException(404, "Unknown payment gateway.");
        return g;
    }

    /** The gateway new checkouts use. */
    public PaymentGateway active() {
        String code = settings.findById(KEY).map(PaymentSetting::getValue).orElse(defaultCode);
        PaymentGateway g = byCode.get(code == null ? "" : code.toUpperCase());
        return g != null ? g : byCode.get("RAZORPAY");
    }

    public void setActive(String code) {
        PaymentGateway g = get(code);
        if (!g.isConfigured()) throw new BillingException(400, g.label() + " keys are not set on the server yet.");
        PaymentSetting s = settings.findById(KEY).orElseGet(() -> new PaymentSetting(KEY, g.code()));
        s.setValue(g.code());
        settings.save(s);
    }

    public List<Map<String, Object>> list() {
        String active = active().code();
        List<Map<String, Object>> out = new ArrayList<>();
        for (PaymentGateway g : byCode.values()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("code", g.code()); m.put("label", g.label()); m.put("configured", g.isConfigured()); m.put("active", g.code().equals(active));
            out.add(m);
        }
        return out;
    }
}
