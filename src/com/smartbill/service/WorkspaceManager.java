package com.smartbill.service;

import com.smartbill.event.HighUsageAlertListener;
import com.smartbill.event.LoggingBillListener;
import com.smartbill.model.User;
import com.smartbill.report.ReportGenerator;
import com.smartbill.util.AppLogger;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Logger;

/** Gives every account its own bills, alerts and reports. */
public class WorkspaceManager {
    private static final Logger LOG = AppLogger.get(WorkspaceManager.class);

    public record Workspace(BillingService billing, ReportGenerator reports, HighUsageAlertListener alerts) { }

    private final Path dataDir;
    private final Map<String, Workspace> spaces = new ConcurrentHashMap<>();

    public WorkspaceManager(Path dataDir) { this.dataDir = dataDir; }

    public Workspace forUser(User user) {
        return spaces.computeIfAbsent(user.consumerNumber(), consumer -> {
            Path reportDir = dataDir.resolve("reports").resolve(consumer);   // consumer number is validated, so it is path-safe
            try {
                Files.createDirectories(reportDir);
            } catch (IOException e) {
                LOG.warning("Could not create " + reportDir + ": " + e.getMessage());
            }
            BillingService billing = new BillingService(new BillStore(dataDir.resolve("bills-" + consumer + ".csv")));
            HighUsageAlertListener alerts = new HighUsageAlertListener();
            billing.addListener(new LoggingBillListener());
            billing.addListener(alerts);
            billing.loadSaved();
            return new Workspace(billing, new ReportGenerator(billing, reportDir), alerts);
        });
    }
}
