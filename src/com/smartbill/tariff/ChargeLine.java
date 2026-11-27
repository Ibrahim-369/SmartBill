package com.smartbill.tariff;

/** One line of the energy-charge breakdown, e.g. "101 - 300 units: 150 x 5.00". */
public record ChargeLine(String label, int units, double rate, double amount) { }
