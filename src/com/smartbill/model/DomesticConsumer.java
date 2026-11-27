package com.smartbill.model;

import com.smartbill.tariff.DomesticTariff;
import com.smartbill.tariff.Tariff;

public class DomesticConsumer extends Consumer {
    private final Tariff tariff = new DomesticTariff();
    @Override public String getCategory() { return "DOMESTIC"; }
    @Override public Tariff getTariff() { return tariff; }
}
