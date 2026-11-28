package com.tenemsa.platform.payroll.service;

import java.time.Month;

/**
 * Indian payroll arithmetic, kept free of Spring and the database so it can be tested on its own.
 * The rates are inputs (see {@link Rules}); the defaults are the figures in force when this was written and must be confirmed by the company's
 * accountant. Not covered: surcharge, arrears, bonus, gratuity, LWF, TDS already deducted elsewhere, and tax on perquisites.
 */
public final class PayrollCalculator {
    private PayrollCalculator() {}

    public record Rules(boolean pfEnabled, double pfCeiling, double pfRate, boolean esiEnabled, double esiLimit, double esiEmployeeRate, double esiEmployerRate, String ptMode, double ptFixed) {}
    public record Pay(double basic, double hra, double special, double other, String regime, double declaredAnnual, boolean ptExempt) {
        public double gross() { return basic + hra + special + other; }
    }
    public record Result(double basic, double hra, double special, double other, double gross, double pfEmployee, double esiEmployee, double profTax, double tds,
                         double totalDeductions, double netPay, double pfEmployer, double esiEmployer, double edliAdmin, double employerCost) {}

    public static final double CESS = 0.04;
    public static final double NEW_STANDARD_DEDUCTION = 75_000, OLD_STANDARD_DEDUCTION = 50_000;
    public static final double NEW_REBATE_LIMIT = 1_200_000, OLD_REBATE_LIMIT = 500_000, OLD_REBATE_MAX = 12_500;

    public static double r2(double v) { return Math.round(v * 100.0) / 100.0; }

    /** Slab tax before rebate and cess. */
    static double slabTax(double income, double[][] slabs) {
        double tax = 0;
        for (int i = 0; i < slabs.length; i++) {
            double from = slabs[i][0], rate = slabs[i][1], to = i + 1 < slabs.length ? slabs[i + 1][0] : Double.MAX_VALUE;
            if (income > from) tax += (Math.min(income, to) - from) * rate;
        }
        return tax;
    }
    private static final double[][] NEW = {{0, 0}, {400_000, 0.05}, {800_000, 0.10}, {1_200_000, 0.15}, {1_600_000, 0.20}, {2_000_000, 0.25}, {2_400_000, 0.30}};
    private static final double[][] OLD = {{0, 0}, {250_000, 0.05}, {500_000, 0.20}, {1_000_000, 0.30}};

    /** Yearly income tax with cess for a salaried person under the chosen regime. Old regime: declared deductions (80C, HRA, etc.) and professional tax come off first. */
    public static double annualTax(double annualGross, String regime, double declaredAnnual, double annualProfTax) {
        boolean old = "OLD".equals(regime);
        double taxable = Math.max(0, annualGross - (old ? OLD_STANDARD_DEDUCTION + Math.max(0, declaredAnnual) + annualProfTax : NEW_STANDARD_DEDUCTION));
        double tax = slabTax(taxable, old ? OLD : NEW);
        if (old) { if (taxable <= OLD_REBATE_LIMIT) tax = Math.max(0, tax - OLD_REBATE_MAX); }
        else if (taxable <= NEW_REBATE_LIMIT) tax = 0;
        else tax = Math.min(tax, taxable - NEW_REBATE_LIMIT); // marginal relief just above the rebate limit
        return r2(tax * (1 + CESS));
    }

    /** Professional tax for one month. Maharashtra's general slab; other states can use a fixed monthly amount. */
    public static double professionalTax(Rules r, double monthlyGross, Month month, boolean exempt) {
        if (exempt || r.ptMode() == null) return 0;
        return switch (r.ptMode()) {
            case "MAHARASHTRA" -> monthlyGross <= 7_500 ? 0 : monthlyGross <= 10_000 ? 175 : (month == Month.FEBRUARY ? 300 : 200);
            case "FIXED" -> monthlyGross > 0 ? Math.max(0, r.ptFixed()) : 0;
            default -> 0;
        };
    }

    /**
     * One month's pay. {@code paidDays} out of {@code daysInPeriod} prorates every earning; PF follows the earned basic up to the ceiling, ESI applies when the
     * full monthly gross is within the limit and is rounded up to the next rupee, and TDS is the projected yearly tax spread evenly over 12 months.
     */
    public static Result monthly(Pay p, Rules r, double paidDays, int daysInPeriod, Month month) {
        double f = daysInPeriod <= 0 ? 0 : Math.max(0, Math.min(1, paidDays / daysInPeriod));
        double basic = r2(p.basic() * f), hra = r2(p.hra() * f), special = r2(p.special() * f), other = r2(p.other() * f);
        double gross = r2(basic + hra + special + other);

        double pfBase = Math.min(basic, r.pfCeiling());
        double pfEmp = r.pfEnabled() ? r2(pfBase * r.pfRate() / 100.0) : 0;
        double pfEr = r.pfEnabled() ? r2(pfBase * r.pfRate() / 100.0) : 0;
        double edli = r.pfEnabled() ? r2(pfBase * 0.01) : 0; // EDLI 0.5% + EPFO admin charges 0.5%, paid by the employer on top

        boolean esiApplies = r.esiEnabled() && p.gross() <= r.esiLimit();
        double esiEmp = esiApplies ? Math.ceil(gross * r.esiEmployeeRate() / 100.0 - 1e-9) : 0;
        double esiEr = esiApplies ? Math.ceil(gross * r.esiEmployerRate() / 100.0 - 1e-9) : 0;

        double pt = professionalTax(r, gross, month, p.ptExempt());
        double annualPt = "OLD".equals(p.regime()) ? pt * 12 : 0;
        double tds = r2(annualTax(p.gross() * 12, p.regime(), p.declaredAnnual(), annualPt) / 12.0);
        tds = Math.min(tds, Math.max(0, gross - pfEmp - esiEmp - pt)); // never take more than the month's pay

        double deductions = r2(pfEmp + esiEmp + pt + tds);
        return new Result(basic, hra, special, other, gross, pfEmp, esiEmp, pt, tds, deductions, r2(gross - deductions), pfEr, esiEr, edli, r2(gross + pfEr + esiEr + edli));
    }
}
