package com.smartbill;

import com.smartbill.service.AuthService;
import com.smartbill.service.UserStore;
import com.smartbill.service.WorkspaceManager;
import com.smartbill.web.WebServer;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Usage: java -cp out com.smartbill.Main [port] [frontend-folder]
 * Settings can also come from environment variables, which is how a hosted deployment configures it:
 * PORT (default 8080), HOST (default 127.0.0.1), DATA_DIR (default data),
 * FRONTEND_DIR (default frontend/dist), COOKIE_SECURE (default false; true when served over HTTPS).
 */
public class Main {
    public static void main(String[] args) throws Exception {
        int port = args.length > 0 ? Integer.parseInt(args[0]) : Integer.parseInt(env("PORT", "8080"));
        Path frontend = Path.of(args.length > 1 ? args[1] : env("FRONTEND_DIR", "frontend/dist"));
        Path data = Path.of(env("DATA_DIR", "data"));
        String host = env("HOST", "127.0.0.1");
        boolean secureCookie = Boolean.parseBoolean(env("COOKIE_SECURE", "false"));
        Files.createDirectories(data);

        UserStore users = new UserStore(data.resolve("users.csv"));
        users.load();

        WebServer server = new WebServer(host, port, frontend, new AuthService(users),
            new WorkspaceManager(data), secureCookie);
        server.start();
        Runtime.getRuntime().addShutdownHook(new Thread(server::stop));
    }

    private static String env(String name, String fallback) {
        String value = System.getenv(name);
        return value == null || value.isBlank() ? fallback : value;
    }
}
