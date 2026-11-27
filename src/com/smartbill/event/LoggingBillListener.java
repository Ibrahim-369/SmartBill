package com.smartbill.event;

import com.smartbill.util.AppLogger;
import java.util.logging.Logger;

public class LoggingBillListener implements BillListener {
    private static final Logger LOG = AppLogger.get(LoggingBillListener.class);

    @Override public void onBillGenerated(BillEvent e) {
        LOG.info(() -> String.format("Bill generated: %s %s units=%d total=%.2f",
            e.bill().category(), e.bill().month(), e.bill().units(), e.bill().total()));
    }
}
