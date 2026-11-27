package com.smartbill.service;

import com.smartbill.event.BillEvent;
import com.smartbill.event.BillListener;
import com.smartbill.exception.BillingException;
import com.smartbill.exception.InvalidReadingException;
import com.smartbill.model.Bill;
import com.smartbill.model.BillRequest;
import com.smartbill.model.Consumer;
import com.smartbill.model.ConsumerFactory;
import com.smartbill.tariff.Tariff;
import com.smartbill.util.AppLogger;
import java.time.YearMonth;
import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.logging.Logger;
import java.util.stream.Collectors;

public class BillingService {
    private static final Logger LOG = AppLogger.get(BillingService.class);

    private final BillStore store;
    private final List<BillListener> listeners = new CopyOnWriteArrayList<>();
    private final Map<String, BillRequest> requests = new LinkedHashMap<>();
    private final Map<String, TreeMap<YearMonth, Bill>> history = new HashMap<>();

    public BillingService(BillStore store) { this.store = store; }

    public void addListener(BillListener l) { listeners.add(l); }

    /** Rebuilds saved bills at start-up (no events fired). */
    public synchronized void loadSaved() {
        List<BillRequest> saved = store.load();
        saved.sort(Comparator.comparing(BillRequest::month));
        for (BillRequest r : saved) {
            try {
                Bill b = compute(r);
                requests.put(key(b.category(), b.month()), r);
            } catch (BillingException e) {
                LOG.warning("Ignoring saved bill: " + e.getMessage());
            }
        }
        LOG.info("Loaded " + requests.size() + " saved bill(s)");
    }

    public synchronized Bill generateBill(BillRequest r) throws BillingException {
        Bill bill = compute(r);
        requests.put(key(bill.category(), bill.month()),
            new BillRequest(bill.category(), bill.month(), r.previous(), r.current(), r.loadKw()));
        store.save(requests.values());
        BillEvent event = new BillEvent(bill);
        listeners.forEach(l -> l.onBillGenerated(event));
        return bill;
    }

    public synchronized boolean deleteBill(String category, YearMonth month) {
        TreeMap<YearMonth, Bill> perType = history.get(category);
        boolean removed = perType != null && perType.remove(month) != null;
        requests.remove(key(category, month));
        if (removed) {
            store.save(requests.values());
            LOG.info("Deleted bill " + category + " " + month);
        }
        return removed;
    }

    public synchronized List<Bill> allBills() {
        return history.values().stream().flatMap(m -> m.values().stream())
            .sorted(Comparator.comparing(Bill::month).reversed().thenComparing(Bill::category))
            .collect(Collectors.toList());
    }

    public synchronized List<Bill> billsForMonth(YearMonth month) {
        return allBills().stream().filter(b -> b.month().equals(month)).collect(Collectors.toList());
    }

    // ---------------------------------------------------------------------
    /** Calculates a bill without saving it (used for the live preview). */
    public synchronized Bill previewBill(BillRequest r) throws BillingException {
        return build(r, false);
    }

    private Bill compute(BillRequest r) throws BillingException { return build(r, true); }

    private Bill build(BillRequest r, boolean save) throws BillingException {
        if (r.previous() < 0 || r.current() < 0) {
            throw new InvalidReadingException("Meter readings cannot be negative");
        }
        if (r.current() < r.previous()) {
            throw new InvalidReadingException(
                "Current reading (" + r.current() + ") is lower than previous (" + r.previous() + ")");
        }
        Consumer consumer = ConsumerFactory.create(r.category(), r.loadKw());
        Tariff tariff = consumer.getTariff();                       // polymorphic call
        String category = consumer.getCategory();

        int units = r.current() - r.previous();
        double energy = round(tariff.energyCharge(units));
        double fixed = round(tariff.fixedCharge());
        double duty = round((energy + fixed) * tariff.dutyRate());
        double total = round(energy + fixed + duty);

        double avg = units > 0 ? round(total / units) : 0;
        double daily = round((double) units / r.month().lengthOfMonth());
        double marginal = round(tariff.energyCharge(units + 1) - tariff.energyCharge(units));
        int reduced = (int) Math.round(units * 0.9);
        double saving = round((tariff.energyCharge(units) - tariff.energyCharge(reduced)) * (1 + tariff.dutyRate()));

        TreeMap<YearMonth, Bill> perType = history.computeIfAbsent(category, k -> new TreeMap<>());
        Bill previousMonth = perType.get(r.month().minusMonths(1));
        Double prevTotal = previousMonth == null ? null : previousMonth.total();
        Double change = (prevTotal == null || prevTotal == 0) ? null : (total - prevTotal) / prevTotal * 100.0;

        Bill bill = new Bill(category, tariff.name(), r.month(), r.previous(), r.current(), units,
            tariff.breakdown(units), energy, fixed, duty, total, avg, daily, marginal, saving, prevTotal, change, r.loadKw());
        if (save && perType.put(r.month(), bill) != null) {
            LOG.info("Replaced existing " + category + " bill for " + r.month());
        }
        return bill;
    }

    private static String key(String category, YearMonth month) { return category + "|" + month; }
    private static double round(double v) { return Math.round(v * 100.0) / 100.0; }
}
