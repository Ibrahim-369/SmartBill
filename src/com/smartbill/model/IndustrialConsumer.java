package com.smartbill.model;

import com.smartbill.tariff.IndustrialTariff;
import com.smartbill.tariff.Tariff;

public class IndustrialConsumer extends Consumer {
    private final Tariff tariff;

    public IndustrialConsumer(double sanctionedLoadKw) {
        this.tariff = new IndustrialTariff(sanctionedLoadKw);
    }
    @Override public String getCategory() { return "INDUSTRIAL"; }
    @Override public Tariff getTariff() { return tariff; }
}
