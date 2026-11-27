package com.smartbill.web;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Map;

/** Serves the built React app (frontend/dist). Unknown page routes fall back to index.html. */
final class StaticFiles implements HttpHandler {
    private static final Map<String, String> TYPES = Map.ofEntries(
        Map.entry("html", "text/html; charset=utf-8"), Map.entry("js", "text/javascript; charset=utf-8"),
        Map.entry("mjs", "text/javascript; charset=utf-8"), Map.entry("css", "text/css; charset=utf-8"),
        Map.entry("json", "application/json; charset=utf-8"), Map.entry("svg", "image/svg+xml"),
        Map.entry("png", "image/png"), Map.entry("jpg", "image/jpeg"), Map.entry("jpeg", "image/jpeg"),
        Map.entry("ico", "image/x-icon"), Map.entry("woff2", "font/woff2"), Map.entry("woff", "font/woff"),
        Map.entry("txt", "text/plain; charset=utf-8"), Map.entry("map", "application/json"));

    private static final String NOT_BUILT = """
        <!doctype html><meta charset="utf-8"><title>Unit Bill</title>
        <body style="font-family:system-ui;max-width:42rem;margin:3rem auto;padding:0 1rem;line-height:1.5">
        <h1>The web interface has not been built yet</h1>
        <p>Open a terminal in the <b>frontend</b> folder and run:</p>
        <pre>npm install
        npm run build</pre>
        <p>Then restart this server from the project folder. While developing you can run
        <code>npm run dev</code> instead and open http://localhost:5173.</p></body>
        """;

    private final Path root;

    StaticFiles(Path root) { this.root = root.toAbsolutePath().normalize(); }

    @Override
    public void handle(HttpExchange ex) throws IOException {
        try {
            String method = ex.getRequestMethod();
            boolean head = "HEAD".equals(method);
            if (!"GET".equals(method) && !head) {
                respond(ex, 405, "text/plain; charset=utf-8", "Method not allowed".getBytes(StandardCharsets.UTF_8), false);
                return;
            }
            String path = ex.getRequestURI().getPath();
            if (path.startsWith("/api/")) {
                respond(ex, 404, "application/json; charset=utf-8",
                    "{\"error\":\"Unknown API endpoint\"}".getBytes(StandardCharsets.UTF_8), head);
                return;
            }
            Path index = root.resolve("index.html");
            if (!Files.isRegularFile(index)) {
                respond(ex, 503, "text/html; charset=utf-8", NOT_BUILT.getBytes(StandardCharsets.UTF_8), head);
                return;
            }
            Path target;
            try {
                target = "/".equals(path) ? index : root.resolve(path.substring(1)).normalize();
            } catch (InvalidPathException e) {
                respond(ex, 404, "text/plain; charset=utf-8", "Not found".getBytes(StandardCharsets.UTF_8), head);
                return;
            }
            if (!target.startsWith(root)) {
                respond(ex, 404, "text/plain; charset=utf-8", "Not found".getBytes(StandardCharsets.UTF_8), head);
                return;
            }
            if (!Files.isRegularFile(target)) {
                String last = path.substring(path.lastIndexOf('/') + 1);
                if (last.contains(".")) {                       // a missing asset, not a page route
                    respond(ex, 404, "text/plain; charset=utf-8", "Not found".getBytes(StandardCharsets.UTF_8), head);
                    return;
                }
                target = index;
            }
            String name = target.getFileName().toString();
            String ext = name.contains(".") ? name.substring(name.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT) : "";
            respond(ex, 200, TYPES.getOrDefault(ext, "application/octet-stream"), Files.readAllBytes(target), head);
        } finally {
            ex.close();
        }
    }

    private void respond(HttpExchange ex, int code, String type, byte[] body, boolean head) throws IOException {
        ex.getResponseHeaders().set("Content-Type", type);
        ex.getResponseHeaders().set("Cache-Control", "no-cache");
        ex.getResponseHeaders().set("X-Content-Type-Options", "nosniff");
        if (head) {
            ex.sendResponseHeaders(code, -1);
            return;
        }
        ex.sendResponseHeaders(code, body.length);
        try (OutputStream os = ex.getResponseBody()) { os.write(body); }
    }
}
