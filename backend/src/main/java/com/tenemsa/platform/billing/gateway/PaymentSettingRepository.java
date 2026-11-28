package com.tenemsa.platform.billing.gateway;

import org.springframework.data.jpa.repository.JpaRepository;

public interface PaymentSettingRepository extends JpaRepository<PaymentSetting, String> {}
