package com.smartbill.model;

import com.smartbill.tariff.Tariff;

/** Abstract parent; each connection type decides its category and tariff (polymorphism). */
public abstract class Consumer {
    public abstract String getCategory();
    public abstract Tariff getTariff();
}
