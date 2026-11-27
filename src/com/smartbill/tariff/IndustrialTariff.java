package com.smartbill.tariff;

import java.util.List;

/** Flat energy rate plus a demand charge based on sanctioned load. */
public class IndustrialTariff implements Tariff {
    private static final double RATE_PER_UNIT = 6.50;
    private static final double DEMAND_CHARGE_PER_KW = 150.0;
    private final double sanctionedLoadKw;

    public IndustrialTariff(double sanctionedLoadKw) { this.sanctionedLoadKw = sanctionedLoadKw; }

    @Override public String name() { return "Industrial flat + demand charge"; }
    @Override public double fixedCharge() { return sanctionedLoadKw * DEMAND_CHARGE_PER_KW; }
    @Override public double dutyRate() { return 0.12; }

    @Override public List<ChargeLine> breakdown(int units) {
        return units <= 0 ? List.of()
                : List.of(new ChargeLine("Flat rate", units, RATE_PER_UNIT, units * RATE_PER_UNIT));
    }

    @Override public List<String> rateSummary() {
        return List.of("All units: Rs " + String.format(java.util.Locale.US, "%.2f", RATE_PER_UNIT) + " per unit",
            "Demand charge: Rs " + String.format(java.util.Locale.US, "%.0f", DEMAND_CHARGE_PER_KW)
                + " per kW of sanctioned load each month");
    }
}
