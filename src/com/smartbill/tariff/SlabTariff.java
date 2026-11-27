package com.smartbill.tariff;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Common slab-based calculation; subclasses only declare their slabs. */
public abstract class SlabTariff implements Tariff {

    protected record Slab(int upTo, double ratePerUnit) { }

    protected abstract List<Slab> slabs();

    @Override
    public List<ChargeLine> breakdown(int units) {
        List<ChargeLine> lines = new ArrayList<>();
        int previousLimit = 0;
        for (Slab slab : slabs()) {
            if (units <= previousLimit) break;
            int inSlab = Math.min(units, slab.upTo()) - previousLimit;
            String label = slab.upTo() == Integer.MAX_VALUE
                    ? "Above " + previousLimit + " units"
                    : (previousLimit + 1) + " - " + slab.upTo() + " units";
            lines.add(new ChargeLine(label, inSlab, slab.ratePerUnit(), inSlab * slab.ratePerUnit()));
            previousLimit = slab.upTo();
        }
        return lines;
    }

    @Override
    public List<String> rateSummary() {
        List<String> out = new ArrayList<>();
        int previousLimit = 0;
        for (Slab slab : slabs()) {
            String range;
            if (slab.upTo() == Integer.MAX_VALUE) range = "Above " + previousLimit + " units";
            else if (previousLimit == 0) range = "First " + slab.upTo() + " units";
            else range = "Next " + (slab.upTo() - previousLimit) + " units";
            out.add(range + ": Rs " + String.format(Locale.US, "%.2f", slab.ratePerUnit()) + " per unit");
            previousLimit = slab.upTo();
        }
        out.add("Fixed charge: Rs " + String.format(Locale.US, "%.0f", fixedCharge()) + " per month");
        return out;
    }
}
