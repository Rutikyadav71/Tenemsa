package com.tenemsa.platform.billing.gateway;

import jakarta.persistence.*;

/** One platform-wide payment setting, e.g. which gateway is active. */
@Entity
@Table(name = "payment_settings")
public class PaymentSetting {
    @Id @Column(name = "setting_key", length = 40) private String key;
    @Column(name = "setting_value", nullable = false, length = 100) private String value;

    protected PaymentSetting() {}
    public PaymentSetting(String key, String value) { this.key = key; this.value = value; }
    public String getKey() { return key; }
    public String getValue() { return value; } public void setValue(String v) { value = v; }
}
