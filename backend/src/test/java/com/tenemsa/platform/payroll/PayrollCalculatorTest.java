package com.tenemsa.platform.payroll;

import com.tenemsa.platform.payroll.service.PayrollCalculator;
import com.tenemsa.platform.payroll.service.PayrollCalculator.Pay;
import com.tenemsa.platform.payroll.service.PayrollCalculator.Result;
import com.tenemsa.platform.payroll.service.PayrollCalculator.Rules;
import org.junit.jupiter.api.Test;

import java.time.Month;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/** Plain arithmetic checks for the Indian payroll rules; no Spring and no database. */
class PayrollCalculatorTest {

    private static final Rules RULES = new Rules(true, 25_000, 12, true, 21_000, 0.75, 3.25, "MAHARASHTRA", 0);

    @Test
    void newRegimeIsFreeUpTo12LakhAfterRebate() {
        assertThat(PayrollCalculator.annualTax(1_200_000, "NEW", 0, 0)).isEqualTo(0.0);
        assertThat(PayrollCalculator.annualTax(1_275_000, "NEW", 0, 0)).isEqualTo(0.0); // 12.75L less 75,000 standard deduction
    }

    @Test
    void newRegimeSlabsAndCess() {
        assertThat(PayrollCalculator.annualTax(1_800_000, "NEW", 0, 0)).isEqualTo(150_800.0); // 17.25L taxable: 1,45,000 plus 4% cess
    }

    @Test
    void marginalReliefStopsTaxJumpingPastTheRebateLimit() {
        assertThat(PayrollCalculator.annualTax(1_300_000, "NEW", 0, 0)).isEqualTo(26_000.0); // only the 25,000 above 12L, plus cess
    }

    @Test
    void oldRegimeUsesDeclaredDeductionsAndProfessionalTax() {
        assertThat(PayrollCalculator.annualTax(1_200_000, "OLD", 150_000, 0)).isEqualTo(117_000.0);
        assertThat(PayrollCalculator.annualTax(1_200_000, "OLD", 150_000, 2_500)).isLessThan(117_000.0);
        assertThat(PayrollCalculator.annualTax(700_000, "OLD", 150_000, 0)).isEqualTo(0.0); // taxable 5L, rebate
    }

    @Test
    void aSalaryAboveTheEsiLimitGetsPfProfessionalTaxAndTds() {
        Result r = PayrollCalculator.monthly(new Pay(75_000, 30_000, 45_000, 0, "NEW", 0, false), RULES, 30, 30, Month.NOVEMBER);
        assertThat(r.gross()).isEqualTo(150_000.0);
        assertThat(r.pfEmployee()).isEqualTo(3_000.0);   // 12% of the 25,000 ceiling
        assertThat(r.pfEmployer()).isEqualTo(3_000.0);
        assertThat(r.edliAdmin()).isEqualTo(250.0);
        assertThat(r.esiEmployee()).isEqualTo(0.0);
        assertThat(r.profTax()).isEqualTo(200.0);
        assertThat(r.tds()).isCloseTo(12_566.67, within(0.01));
        assertThat(r.netPay()).isCloseTo(134_233.33, within(0.01));
    }

    @Test
    void aLowSalaryGetsEsiRoundedUpAndFebruaryProfessionalTax() {
        Result r = PayrollCalculator.monthly(new Pay(10_000, 4_000, 4_000, 0, "NEW", 0, false), RULES, 28, 28, Month.FEBRUARY);
        assertThat(r.esiEmployee()).isEqualTo(135.0);
        assertThat(r.esiEmployer()).isEqualTo(585.0);
        assertThat(r.profTax()).isEqualTo(300.0);
        assertThat(r.pfEmployee()).isEqualTo(1_200.0);
        assertThat(r.tds()).isEqualTo(0.0);
    }

    @Test
    void lossOfPayProratesEarningsAndExemptPeopleSkipProfessionalTax() {
        Result r = PayrollCalculator.monthly(new Pay(30_000, 0, 0, 0, "NEW", 0, true), RULES, 15, 30, Month.NOVEMBER);
        assertThat(r.basic()).isEqualTo(15_000.0);
        assertThat(r.profTax()).isEqualTo(0.0);
        assertThat(r.pfEmployee()).isEqualTo(1_800.0);
    }

    @Test
    void switchedOffRulesDeductNothing() {
        Rules off = new Rules(false, 25_000, 12, false, 21_000, 0.75, 3.25, "NONE", 0);
        Result r = PayrollCalculator.monthly(new Pay(15_000, 0, 0, 0, "NEW", 0, false), off, 30, 30, Month.MARCH);
        assertThat(r.totalDeductions()).isEqualTo(0.0);
        assertThat(r.netPay()).isEqualTo(15_000.0);
    }
}
