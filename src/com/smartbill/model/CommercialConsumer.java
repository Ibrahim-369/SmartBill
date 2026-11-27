package com.smartbill.model;

import com.smartbill.tariff.CommercialTariff;
import com.smartbill.tariff.Tariff;

public class CommercialConsumer extends Consumer {
    private final Tariff tariff = new CommercialTariff();
    @Override public String getCategory() { return "COMMERCIAL"; }
    @Override public Tariff getTariff() { return tariff; }
}
