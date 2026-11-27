package com.smartbill.service;

import com.smartbill.model.BillRequest;
import com.smartbill.util.AppLogger;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.logging.Logger;

/** Saves the bill inputs to a small CSV file so history survives restarts. */
public class BillStore {
    private static final Logger LOG = AppLogger.get(BillStore.class);
    private final Path file;

    public BillStore(Path file) { this.file = file; }

    public List<BillRequest> load() {
        List<BillRequest> result = new ArrayList<>();
        if (!Files.exists(file)) return result;
        try {
            for (String line : Files.readAllLines(file)) {
                if (line.isBlank()) continue;
                try {
                    String[] p = line.split(",");
                    result.add(new BillRequest(p[0], YearMonth.parse(p[1]),
                        Integer.parseInt(p[2]), Integer.parseInt(p[3]), Double.parseDouble(p[4])));
                } catch (RuntimeException e) {
                    LOG.warning("Skipping unreadable line in " + file + ": " + line);
                }
            }
        } catch (IOException e) {
            LOG.severe("Could not read " + file + ": " + e.getMessage());
        }
        return result;
    }

    public void save(Collection<BillRequest> requests) {
        List<String> lines = new ArrayList<>();
        for (BillRequest r : requests) {
            lines.add(r.category() + "," + r.month() + "," + r.previous() + "," + r.current() + "," + r.loadKw());
        }
        try {
            Files.write(file, lines);
        } catch (IOException e) {
            LOG.severe("Could not save " + file + ": " + e.getMessage());
        }
    }
}
