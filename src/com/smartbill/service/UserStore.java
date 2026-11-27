package com.smartbill.service;

import com.smartbill.exception.RegistrationException;
import com.smartbill.model.User;
import com.smartbill.util.AppLogger;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.logging.Logger;

/** Accounts saved in a small pipe-separated file (names and secrets are Base64). */
public class UserStore {
    private static final Logger LOG = AppLogger.get(UserStore.class);
    private final Path file;
    private final Map<String, User> users = new LinkedHashMap<>();

    public UserStore(Path file) { this.file = file; }

    public synchronized void load() {
        users.clear();
        if (!Files.exists(file)) return;
        try {
            Base64.Decoder dec = Base64.getDecoder();
            for (String line : Files.readAllLines(file)) {
                if (line.isBlank()) continue;
                try {
                    String[] p = line.split("\\|", -1);
                    users.put(p[0], new User(p[0], new String(dec.decode(p[1]), StandardCharsets.UTF_8), p[2], p[3],
                        Double.parseDouble(p[4]), dec.decode(p[5]), dec.decode(p[6])));
                } catch (RuntimeException e) {
                    LOG.warning("Skipping an unreadable account line in " + file);
                }
            }
        } catch (IOException e) {
            LOG.severe("Could not read " + file + ": " + e.getMessage());
        }
        LOG.info("Loaded " + users.size() + " account(s)");
    }

    public synchronized Optional<User> find(String consumerNumber) {
        return Optional.ofNullable(users.get(consumerNumber));
    }

    public synchronized void add(User user) throws RegistrationException {
        if (users.containsKey(user.consumerNumber())) {
            throw new RegistrationException("That consumer number is already registered. Sign in instead.");
        }
        users.put(user.consumerNumber(), user);
        try {
            save();
        } catch (IOException e) {
            users.remove(user.consumerNumber());
            LOG.severe("Could not save accounts: " + e.getMessage());
            throw new RegistrationException("Your account could not be saved. Check the server log.");
        }
    }

    private void save() throws IOException {
        Base64.Encoder enc = Base64.getEncoder();
        List<String> lines = new ArrayList<>();
        for (User u : users.values()) {
            lines.add(String.join("|", u.consumerNumber(),
                enc.encodeToString(u.fullName().getBytes(StandardCharsets.UTF_8)),
                u.meterNumber(), u.connectionType(), String.valueOf(u.loadKw()),
                enc.encodeToString(u.salt()), enc.encodeToString(u.passwordHash())));
        }
        Path parent = file.toAbsolutePath().getParent();
        if (parent != null) Files.createDirectories(parent);
        Files.write(file, lines);
    }
}
