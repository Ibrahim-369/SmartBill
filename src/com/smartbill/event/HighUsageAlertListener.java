package com.smartbill.event;

import com.smartbill.util.AppLogger;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.logging.Logger;

/** Raises an alert when monthly units cross a per-type threshold. */
public class HighUsageAlertListener implements BillListener {
    private static final Logger LOG = AppLogger.get(HighUsageAlertListener.class);
    private final List<String> alerts = new CopyOnWriteArrayList<>();

    private int thresholdFor(String category) {
        return switch (category) {
            case "DOMESTIC" -> 400;
            case "COMMERCIAL" -> 2000;
            default -> 20000;
        };
    }

    @Override public void onBillGenerated(BillEvent e) {
        int limit = thresholdFor(e.bill().category());
        if (e.bill().units() > limit) {
            String msg = String.format("HIGH USAGE: %s used %d units in %s (limit %d)",
                e.bill().category(), e.bill().units(), e.bill().month(), limit);
            alerts.add(msg);
            LOG.warning(msg);
        }
    }

    public List<String> getAlerts() { return List.copyOf(alerts); }
}
