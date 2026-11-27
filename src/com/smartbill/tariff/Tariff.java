package com.smartbill.tariff;

import java.util.List;

/** Strategy interface: each connection type supplies its own tariff. */
public interface Tariff {
    String name();
    double fixedCharge();
    List<ChargeLine> breakdown(int units);

    default double energyCharge(int units) {
        return breakdown(units).stream().mapToDouble(ChargeLine::amount).sum();
    }

    /** Plain-language rate lines for the tariffs page. */
    default List<String> rateSummary() { return List.of(); }

    /** Electricity duty applied on (energy + fixed). */
    default double dutyRate() { return 0.05; }
}
