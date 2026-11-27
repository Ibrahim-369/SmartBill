package com.smartbill.model;

import java.time.YearMonth;

/** What the user typed in; this is also what gets saved to disk. */
public record BillRequest(String category, YearMonth month, int previous, int current, double loadKw) { }
