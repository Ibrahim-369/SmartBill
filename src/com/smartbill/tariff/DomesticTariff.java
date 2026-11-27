package com.smartbill.tariff;

import java.util.List;

public class DomesticTariff extends SlabTariff {
    @Override protected List<Slab> slabs() {
        return List.of(new Slab(100, 3.50), new Slab(200, 5.20), new Slab(500, 7.10),
                       new Slab(Integer.MAX_VALUE, 8.60));
    }
    @Override public String name() { return "Domestic slab tariff"; }
    @Override public double fixedCharge() { return 75.0; }
}
