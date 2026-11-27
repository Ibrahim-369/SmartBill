package com.smartbill.report;

import com.smartbill.model.Bill;
import com.smartbill.service.BillingService;
import com.smartbill.tariff.ChargeLine;
import com.smartbill.util.AppLogger;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.YearMonth;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.logging.Logger;
import java.util.stream.Collectors;

public class ReportGenerator {
    private static final Logger LOG = AppLogger.get(ReportGenerator.class);
    private final BillingService billing;

    private final Path reportDir;

    public ReportGenerator(BillingService billing, Path reportDir) {
        this.billing = billing;
        this.reportDir = reportDir;
    }

    /** Detailed report for one month: every saved bill with its breakdown and extra details. */
    public String monthlyReport(YearMonth month) {
        List<Bill> bills = billing.billsForMonth(month);
        StringBuilder sb = new StringBuilder();
        sb.append("MONTHLY ELECTRICITY REPORT - ").append(month).append('\n');
        sb.append("=".repeat(64)).append('\n');
        if (bills.isEmpty()) {
            sb.append("No bills saved for this month.\n");
            return sb.toString();
        }
        double grand = 0;
        int units = 0;
        for (Bill b : bills) {
            sb.append(String.format(Locale.US, "%n[%s] %s%n", b.category(), b.tariffName()));
            sb.append(String.format(Locale.US, "  Units: %d (%.2f per day)%n", b.units(), b.dailyUnits()));
            if (b.previousReading() > 0) {
                sb.append(String.format(Locale.US, "  Meter: %d -> %d%n", b.previousReading(), b.currentReading()));
            }
            for (ChargeLine l : b.lines()) {
                sb.append(String.format(Locale.US, "    %-18s %6d x %6.2f = %10.2f%n",
                    l.label(), l.units(), l.rate(), l.amount()));
            }
            sb.append(String.format(Locale.US,
                "  Energy charge    : %10.2f%n  Fixed / demand   : %10.2f%n"
              + "  Electricity duty : %10.2f%n  TOTAL (Rs)      : %10.2f%n",
                b.energyCharge(), b.fixedCharge(), b.duty(), b.total()));
            sb.append(String.format(Locale.US,
                "  Average cost per unit : %.2f%n  Next unit costs       : %.2f (before duty)%n"
              + "  Cutting use by 10%% saves about Rs %.2f%n",
                b.avgPerUnit(), b.marginalRate(), b.saving10()));
            if (b.changePercent() != null) {
                sb.append(String.format(Locale.US, "  Vs previous month     : %+.1f%% (was Rs %.2f)%n",
                    b.changePercent(), b.prevMonthTotal()));
            }
            grand += b.total();
            units += b.units();
        }
        sb.append('\n').append("-".repeat(64)).append('\n');
        sb.append(String.format(Locale.US, "GRAND TOTAL: %d units, Rs %.2f%n", units, grand));
        return sb.toString();
    }

    /** All-time summary: bill list, totals per type, highest month and a yearly estimate. */
    public String summaryReport() {
        List<Bill> all = billing.allBills();
        StringBuilder sb = new StringBuilder();
        sb.append("ELECTRICITY SUMMARY (ALL SAVED BILLS)\n").append("=".repeat(64)).append('\n');
        if (all.isEmpty()) {
            sb.append("No bills saved yet.\n");
            return sb.toString();
        }
        sb.append(String.format(Locale.US, "%-9s %-11s %8s %12s%n", "Month", "Type", "Units", "Total (Rs)"));
        sb.append("-".repeat(64)).append('\n');
        for (Bill b : all) {
            sb.append(String.format(Locale.US, "%-9s %-11s %8d %12.2f%n",
                b.month(), b.category(), b.units(), b.total()));
        }
        Map<String, List<Bill>> byType = all.stream()
            .collect(Collectors.groupingBy(Bill::category, TreeMap::new, Collectors.toList()));
        sb.append('\n').append("PER TYPE\n").append("-".repeat(64)).append('\n');
        for (Map.Entry<String, List<Bill>> e : byType.entrySet()) {
            List<Bill> list = e.getValue();
            double amount = list.stream().mapToDouble(Bill::total).sum();
            int units = list.stream().mapToInt(Bill::units).sum();
            double avgMonthly = amount / list.size();
            Bill highest = list.stream().max(java.util.Comparator.comparingDouble(Bill::total)).get();
            sb.append(String.format(Locale.US,
                "%s: %d bill(s), %d units, Rs %.2f total%n", e.getKey(), list.size(), units, amount));
            sb.append(String.format(Locale.US,
                "  Average per month: Rs %.2f   Highest: %s (Rs %.2f)%n  Estimated yearly cost at this average: Rs %.2f%n",
                avgMonthly, highest.month(), highest.total(), avgMonthly * 12));
        }
        sb.append('\n').append("-".repeat(64)).append('\n');
        sb.append(String.format(Locale.US, "OVERALL: %d units, Rs %.2f%n",
            all.stream().mapToInt(Bill::units).sum(), all.stream().mapToDouble(Bill::total).sum()));
        return sb.toString();
    }

    /** Writes the monthly report to reports/report-YYYY-MM.txt */
    public Path saveToFile(YearMonth month) throws IOException {
        Path dir = reportDir;
        Files.createDirectories(dir);
        Path file = dir.resolve("report-" + month + ".txt");
        Files.writeString(file, monthlyReport(month));
        LOG.info("Report saved: " + file.toAbsolutePath());
        return file;
    }
}
