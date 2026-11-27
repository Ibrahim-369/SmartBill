package com.smartbill.tariff;

import java.util.List;

public class CommercialTariff extends SlabTariff {
    @Override protected List<Slab> slabs() {
        return List.of(new Slab(500, 7.50), new Slab(Integer.MAX_VALUE, 9.00));
    }
    @Override public String name() { return "Commercial slab tariff"; }
    @Override public double fixedCharge() { return 150.0; }
    @Override public double dutyRate() { return 0.10; }
}
