-- Round 5: a payment-gateway layer (Razorpay, Stripe, ...) and company-level connections.
ALTER TABLE subscriptions RENAME COLUMN razorpay_subscription_id TO gateway_subscription_id;
ALTER TABLE billing_events RENAME COLUMN razorpay_event_id TO gateway_event_id;
ALTER TABLE billing_events RENAME COLUMN razorpay_payment_id TO gateway_payment_id;
ALTER TABLE token_topups RENAME COLUMN razorpay_order_id TO gateway_order_id;
ALTER TABLE token_topups RENAME COLUMN razorpay_payment_id TO gateway_payment_id;

ALTER TABLE subscriptions ADD COLUMN gateway VARCHAR(12) NOT NULL DEFAULT 'RAZORPAY';
ALTER TABLE token_topups ADD COLUMN gateway VARCHAR(12) NOT NULL DEFAULT 'RAZORPAY';
ALTER TABLE plans ADD COLUMN stripe_price_id VARCHAR(60);

CREATE TABLE payment_settings (
    setting_key   VARCHAR(40)  PRIMARY KEY,
    setting_value VARCHAR(100) NOT NULL
);

-- A company-level connection is stored with user_id = 0; this records which admin connected it.
ALTER TABLE connections ADD COLUMN connected_by_user_id BIGINT;
