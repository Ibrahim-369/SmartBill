package com.smartbill.web;

import com.smartbill.exception.AuthenticationException;
import com.smartbill.exception.BillingException;
import com.smartbill.exception.InvalidReadingException;
import com.smartbill.model.Bill;
import com.smartbill.model.BillRequest;
import com.smartbill.model.ConsumerFactory;
import com.smartbill.model.User;
import com.smartbill.service.AuthService;
import com.smartbill.service.WorkspaceManager;
import com.smartbill.service.WorkspaceManager.Workspace;
import com.smartbill.tariff.ChargeLine;
import com.smartbill.util.AppLogger;
import com.smartbill.util.Json;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Collectors;

/** JSON API plus the React app, reachable from this computer only. */
public class WebServer {
    private static final Logger LOG = AppLogger.get(WebServer.class);
    private static final String COOKIE = "session";
    private static final String JSON = "application/json";
    private static final int MAX_BODY = 16 * 1024;

    private interface Endpoint { void handle(HttpExchange ex) throws Exception; }

    private final AuthService auth;
    private final WorkspaceManager workspaces;
    private final HttpServer server;
    private final String host;
    private final boolean secureCookie;
    private final ExecutorService pool = Executors.newFixedThreadPool(8);   // one worker thread per request, 8 at a time

    public WebServer(String host, int port, Path frontendDir, AuthService auth, WorkspaceManager workspaces,
                     boolean secureCookie) throws IOException {
        this.auth = auth;
        this.workspaces = workspaces;
        this.host = host;
        this.secureCookie = secureCookie;
        server = HttpServer.create(new InetSocketAddress(InetAddress.getByName(host), port), 0);
        server.setExecutor(pool);
        server.createContext("/", new StaticFiles(frontendDir));
        api("/api/auth/register", "POST", this::register);
        api("/api/auth/login", "POST", this::login);
        api("/api/auth/logout", "POST", this::logout);
        api("/api/auth/me", "GET", this::me);
        api("/api/billing/calculate", "POST", this::calculate);
        api("/api/readings", null, this::readings);
        api("/api/alerts", "GET", this::alerts);
        api("/api/report", "GET", this::report);
        api("/api/summary", "GET", this::summary);
    }

    public void start() {
        server.start();
        boolean local = server.getAddress().getAddress().isLoopbackAddress();
        LOG.info("Listening on " + host + ":" + server.getAddress().getPort()
            + (local ? " (this computer only)" : " (reachable from other machines)"));
    }

    public void stop() {
        server.stop(0);
        pool.shutdown();
    }

    // ---- account endpoints ----------------------------------------------
    private void register(HttpExchange ex) throws Exception {
        Map<String, String> b = body(ex);
        User user = auth.register(b.get("fullName"), b.get("consumerNumber"), b.get("meterNumber"),
            b.get("connectionType"), number(b.get("loadKw")), b.get("password"));
        startSession(ex, auth.login(user.consumerNumber(), b.get("password")));
        send(ex, 201, JSON, user.toJson());
    }

    private void login(HttpExchange ex) throws Exception {
        Map<String, String> b = body(ex);
        String token = auth.login(b.get("consumerNumber"), b.get("password"));
        User user = auth.userForToken(token).orElseThrow(() -> new AuthenticationException("Could not start a session."));
        startSession(ex, token);
        send(ex, 200, JSON, user.toJson());
    }

    private void logout(HttpExchange ex) throws Exception {
        auth.logout(sessionToken(ex));
        ex.getResponseHeaders().add("Set-Cookie", COOKIE + "=; Path=/; HttpOnly; SameSite=Strict; Max-Age=0" + (secureCookie ? "; Secure" : ""));
        send(ex, 200, JSON, "{\"ok\":true}");
    }

    private void me(HttpExchange ex) throws Exception {
        send(ex, 200, JSON, requireUser(ex).toJson());
    }

    // ---- billing endpoints ----------------------------------------------
    private void calculate(HttpExchange ex) throws Exception {
        User user = requireUser(ex);
        Map<String, String> b = body(ex);
        int units = units(b.get("units"));
        YearMonth month = b.get("month") == null || b.get("month").isBlank() ? YearMonth.now() : YearMonth.parse(b.get("month"));
        Bill bill = workspaces.forUser(user).billing()
            .previewBill(new BillRequest(user.connectionType(), month, 0, units, user.loadKw()));
        double dutyRate = ConsumerFactory.create(user.connectionType(), user.loadKw()).getTariff().dutyRate();
        send(ex, 200, JSON, calculationJson(bill, dutyRate));
    }

    private void readings(HttpExchange ex) throws Exception {
        User user = requireUser(ex);
        Workspace ws = workspaces.forUser(user);
        switch (ex.getRequestMethod()) {
            case "GET" -> send(ex, 200, JSON, ws.billing().allBills().stream()
                .map(WebServer::readingJson).collect(Collectors.joining(",", "[", "]")));
            case "POST" -> {
                Map<String, String> b = body(ex);
                Bill saved = ws.billing().generateBill(new BillRequest(user.connectionType(),
                    month(b.get("month")), 0, units(b.get("units")), user.loadKw()));
                send(ex, 201, JSON, readingJson(saved));
            }
            case "DELETE" -> {
                boolean removed = ws.billing().deleteBill(user.connectionType(), month(query(ex).get("month")));
                if (removed) send(ex, 200, JSON, "{\"deleted\":true}");
                else error(ex, 404, "No reading is saved for that month.");
            }
            default -> error(ex, 405, "Method not allowed");
        }
    }

    private void alerts(HttpExchange ex) throws Exception {
        List<String> list = workspaces.forUser(requireUser(ex)).alerts().getAlerts();
        send(ex, 200, JSON, list.stream().map(Json::quote).collect(Collectors.joining(",", "[", "]")));
    }

    private void report(HttpExchange ex) throws Exception {
        Workspace ws = workspaces.forUser(requireUser(ex));
        String raw = query(ex).get("month");
        YearMonth month = raw == null || raw.isBlank() ? YearMonth.now() : YearMonth.parse(raw);
        String text = ws.reports().monthlyReport(month);
        ws.reports().saveToFile(month);
        send(ex, 200, "text/plain", text);
    }

    private void summary(HttpExchange ex) throws Exception {
        send(ex, 200, "text/plain", workspaces.forUser(requireUser(ex)).reports().summaryReport());
    }

    // ---- JSON shapes ------------------------------------------------------
    private static String readingJson(Bill b) {
        return String.format(Locale.US, "{\"id\":\"%s\",\"month\":\"%s\",\"units\":%d,\"amount\":%.2f}",
            b.month(), b.month(), b.units(), b.total());
    }

    private static String calculationJson(Bill b, double dutyRate) {
        boolean industrial = "INDUSTRIAL".equals(b.category());
        StringBuilder sb = new StringBuilder();
        sb.append(String.format(Locale.US,
            "{\"category\":%s,\"tariffName\":%s,\"units\":%d,\"energy\":%.2f,\"fixed\":%.2f,\"demand\":%.2f,"
          + "\"tax\":%.2f,\"total\":%.2f,\"dutyPercent\":%.0f,\"avgPerUnit\":%.2f,\"marginalRate\":%.2f,"
          + "\"saving10\":%.2f,\"dailyUnits\":%.2f,",
            Json.quote(b.category()), Json.quote(b.tariffName()), b.units(), b.energyCharge(),
            industrial ? 0.0 : b.fixedCharge(), industrial ? b.fixedCharge() : 0.0, b.duty(), b.total(),
            dutyRate * 100, b.avgPerUnit(), b.marginalRate(), b.saving10(), b.dailyUnits()));
        sb.append("\"previousTotal\":").append(b.prevMonthTotal() == null ? "null"
            : String.format(Locale.US, "%.2f", b.prevMonthTotal()));
        sb.append(",\"changePercent\":").append(b.changePercent() == null ? "null"
            : String.format(Locale.US, "%.1f", b.changePercent()));
        sb.append(",\"lines\":[");
        List<ChargeLine> lines = b.lines();
        for (int i = 0; i < lines.size(); i++) {
            ChargeLine l = lines.get(i);
            if (i > 0) sb.append(',');
            sb.append(String.format(Locale.US, "{\"label\":%s,\"units\":%d,\"rate\":%.2f,\"charge\":%.2f}",
                Json.quote(l.label()), l.units(), l.rate(), l.amount()));
        }
        return sb.append("]}").toString();
    }

    // ---- request helpers ----------------------------------------------------
    private void api(String path, String method, Endpoint endpoint) {
        server.createContext(path, ex -> run(ex, method, endpoint));
    }

    private void run(HttpExchange ex, String method, Endpoint endpoint) {
        try {
            String actual = ex.getRequestMethod();
            if (method != null && !method.equals(actual)) { error(ex, 405, "Method not allowed"); return; }
            // State-changing calls must be JSON: browsers cannot send that cross-site without permission.
            if (!"GET".equals(actual) && !isJson(ex)) { error(ex, 415, "Content-Type must be application/json"); return; }
            endpoint.handle(ex);
        } catch (AuthenticationException e) {
            quietError(ex, 401, e.getMessage());
        } catch (BillingException e) {
            quietError(ex, 400, e.getMessage());
        } catch (IllegalArgumentException | DateTimeParseException e) {
            quietError(ex, 400, "Please check the values you entered.");
        } catch (Exception e) {
            LOG.log(Level.SEVERE, "Unhandled error on " + ex.getRequestURI().getPath(), e);
            quietError(ex, 500, "Something went wrong on the server.");
        } finally {
            ex.close();
        }
    }

    private User requireUser(HttpExchange ex) throws AuthenticationException {
        return auth.userForToken(sessionToken(ex))
            .orElseThrow(() -> new AuthenticationException("Please sign in to continue."));
    }

    private String sessionToken(HttpExchange ex) {
        for (String header : ex.getRequestHeaders().getOrDefault("Cookie", List.of())) {
            for (String part : header.split(";")) {
                String t = part.trim();
                if (t.startsWith(COOKIE + "=")) return t.substring(COOKIE.length() + 1);
            }
        }
        return null;
    }

    private void startSession(HttpExchange ex, String token) {
        ex.getResponseHeaders().add("Set-Cookie", COOKIE + "=" + token + "; Path=/; HttpOnly; SameSite=Strict; Max-Age=43200"
            + (secureCookie ? "; Secure" : ""));
    }

    private boolean isJson(HttpExchange ex) {
        String type = ex.getRequestHeaders().getFirst("Content-Type");
        return type != null && type.toLowerCase(Locale.ROOT).startsWith(JSON);
    }

    private Map<String, String> body(HttpExchange ex) throws IOException {
        byte[] raw = ex.getRequestBody().readNBytes(MAX_BODY + 1);
        if (raw.length > MAX_BODY) throw new IllegalArgumentException("Request too large");
        String text = new String(raw, StandardCharsets.UTF_8);
        return text.isBlank() ? new HashMap<>() : Json.parseObject(text);
    }

    private Map<String, String> query(HttpExchange ex) {
        Map<String, String> map = new HashMap<>();
        String q = ex.getRequestURI().getRawQuery();
        if (q == null) return map;
        for (String pair : q.split("&")) {
            if (pair.isBlank()) continue;
            String[] kv = pair.split("=", 2);
            map.put(URLDecoder.decode(kv[0], StandardCharsets.UTF_8),
                    kv.length > 1 ? URLDecoder.decode(kv[1], StandardCharsets.UTF_8) : "");
        }
        return map;
    }

    private static double number(String raw) { return raw == null || raw.isBlank() ? 0 : Double.parseDouble(raw); }

    private static YearMonth month(String raw) {
        if (raw == null || raw.isBlank()) throw new IllegalArgumentException("Month is required");
        return YearMonth.parse(raw);
    }

    private static int units(String raw) throws InvalidReadingException {
        if (raw == null || raw.isBlank()) throw new InvalidReadingException("Enter the units consumed.");
        double v = Double.parseDouble(raw);
        if (Double.isNaN(v) || Double.isInfinite(v)) throw new InvalidReadingException("Enter a valid number of units.");
        if (v < 0) throw new InvalidReadingException("Units cannot be negative.");
        if (v > 100000) throw new InvalidReadingException("Units must be 100000 or fewer.");
        return (int) Math.round(v);
    }

    private void error(HttpExchange ex, int code, String message) throws IOException {
        send(ex, code, JSON, "{\"error\":" + Json.quote(message) + "}");
    }

    private void quietError(HttpExchange ex, int code, String message) {
        try { error(ex, code, message); } catch (IOException ignored) { /* client went away */ }
    }

    private void send(HttpExchange ex, int code, String type, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", type + "; charset=utf-8");
        ex.getResponseHeaders().set("Cache-Control", "no-store");
        ex.getResponseHeaders().set("X-Content-Type-Options", "nosniff");
        ex.sendResponseHeaders(code, bytes.length);
        try (OutputStream os = ex.getResponseBody()) { os.write(bytes); }
    }
}
