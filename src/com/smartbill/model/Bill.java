package com.smartbill.model;

import com.smartbill.tariff.ChargeLine;
import java.time.YearMonth;
import java.util.List;
import java.util.Locale;

public record Bill(String category, String tariffName, YearMonth month,
                   int previousReading, int currentReading, int units,
                   List<ChargeLine> lines,
                   double energyCharge, double fixedCharge, double duty, double total,
                   double avgPerUnit, double dailyUnits, double marginalRate, double saving10,
                   Double prevMonthTotal, Double changePercent, double loadKw) {

    public String toJson() {
        StringBuilder sb = new StringBuilder();
        sb.append(String.format(Locale.US,
            "{\"category\":\"%s\",\"tariff\":\"%s\",\"month\":\"%s\",\"previousReading\":%d,"
          + "\"currentReading\":%d,\"units\":%d,\"lines\":[",
            category, esc(tariffName), month, previousReading, currentReading, units));
        for (int i = 0; i < lines.size(); i++) {
            ChargeLine l = lines.get(i);
            if (i > 0) sb.append(',');
            sb.append(String.format(Locale.US, "{\"label\":\"%s\",\"units\":%d,\"rate\":%.2f,\"amount\":%.2f}",
                esc(l.label()), l.units(), l.rate(), l.amount()));
        }
        sb.append(String.format(Locale.US,
            "],\"energyCharge\":%.2f,\"fixedCharge\":%.2f,\"duty\":%.2f,\"total\":%.2f,"
          + "\"avgPerUnit\":%.2f,\"dailyUnits\":%.2f,\"marginalRate\":%.2f,\"saving10\":%.2f,",
            energyCharge, fixedCharge, duty, total, avgPerUnit, dailyUnits, marginalRate, saving10));
        sb.append("\"prevMonthTotal\":").append(prevMonthTotal == null ? "null"
                : String.format(Locale.US, "%.2f", prevMonthTotal));
        sb.append(",\"changePercent\":").append(changePercent == null ? "null"
                : String.format(Locale.US, "%.1f", changePercent));
        sb.append(String.format(Locale.US, ",\"loadKw\":%.1f}", loadKw));
        return sb.toString();
    }

    private static String esc(String s) { return s.replace("\\", "\\\\").replace("\"", "\\\""); }
}
