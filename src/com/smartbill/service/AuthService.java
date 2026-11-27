package com.smartbill.service;

import com.smartbill.exception.AuthenticationException;
import com.smartbill.exception.BillingException;
import com.smartbill.exception.RegistrationException;
import com.smartbill.model.Consumer;
import com.smartbill.model.ConsumerFactory;
import com.smartbill.model.User;
import com.smartbill.util.AppLogger;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Logger;
import java.util.regex.Pattern;

/** Registration, sign-in, sessions and a simple lock-out after repeated wrong passwords. */
public class AuthService {
    private static final Logger LOG = AppLogger.get(AuthService.class);
    private static final Duration SESSION_TTL = Duration.ofHours(12);
    private static final Duration LOCK_TIME = Duration.ofMinutes(1);
    private static final int MAX_FAILURES = 5;
    private static final Pattern CONSUMER_NO = Pattern.compile("[A-Z0-9_-]{4,20}");
    private static final Pattern METER_NO = Pattern.compile("[A-Z0-9-]{4,20}");
    private static final byte[] DUMMY_SALT = new byte[16];

    private record Session(String consumerNumber, Instant expires) { }

    private static final class Attempts {
        int failures;
        Instant lockedUntil = Instant.EPOCH;
    }

    private final UserStore users;
    private final SecureRandom random = new SecureRandom();
    private final Map<String, Session> sessions = new ConcurrentHashMap<>();
    private final Map<String, Attempts> attempts = new ConcurrentHashMap<>();

    public AuthService(UserStore users) { this.users = users; }

    public User register(String fullName, String consumerNumber, String meterNumber,
                         String connectionType, double loadKw, String password) throws BillingException {
        String name = fullName == null ? "" : fullName.trim();
        String consumer = normalise(consumerNumber);
        String meter = normalise(meterNumber);
        if (name.length() < 2 || name.length() > 60) {
            throw new RegistrationException("Enter your full name (2 to 60 characters).");
        }
        if (!CONSUMER_NO.matcher(consumer).matches()) {
            throw new RegistrationException("Consumer number must be 4 to 20 letters, digits, - or _.");
        }
        if (!METER_NO.matcher(meter).matches()) {
            throw new RegistrationException("Meter number must be 4 to 20 letters, digits or -.");
        }
        if (password == null || password.length() < 8 || password.length() > 64) {
            throw new RegistrationException("Password must be 8 to 64 characters.");
        }
        if (Double.isNaN(loadKw) || Double.isInfinite(loadKw) || loadKw < 0 || loadKw > 100000) {
            throw new RegistrationException("Enter a valid sanctioned load in kW.");
        }
        Consumer consumerType = ConsumerFactory.create(connectionType, loadKw);   // checks type and industrial load
        String category = consumerType.getCategory();
        double load = "INDUSTRIAL".equals(category) ? loadKw : 0;

        byte[] salt = PasswordHasher.newSalt();
        User user = new User(consumer, name, meter, category, load, salt,
            PasswordHasher.hash(password.toCharArray(), salt));
        users.add(user);
        LOG.info("Account created for consumer " + consumer + " (" + category + ")");
        return user;
    }

    /** Returns a new session token, or throws if the credentials are wrong or the account is locked. */
    public String login(String consumerNumber, String password) throws AuthenticationException {
        String consumer = normalise(consumerNumber);
        char[] pw = (password == null ? "" : password).toCharArray();
        Optional<User> found = users.find(consumer);

        if (found.isEmpty()) {
            PasswordHasher.hash(pw, DUMMY_SALT);          // keep timing similar for unknown accounts
            throw new AuthenticationException("Consumer number or password is incorrect.");
        }
        Attempts a = attempts.computeIfAbsent(consumer, k -> new Attempts());
        synchronized (a) {
            if (Instant.now().isBefore(a.lockedUntil)) {
                throw new AuthenticationException("Too many failed attempts. Try again in a minute.");
            }
        }
        boolean ok = PasswordHasher.matches(pw, found.get().salt(), found.get().passwordHash());
        synchronized (a) {
            if (!ok) {
                a.failures++;
                if (a.failures >= MAX_FAILURES) {
                    a.lockedUntil = Instant.now().plus(LOCK_TIME);
                    a.failures = 0;
                    LOG.warning("Sign-in locked for one minute: " + consumer);
                }
                throw new AuthenticationException("Consumer number or password is incorrect.");
            }
            a.failures = 0;
        }
        return newSession(consumer);
    }

    public Optional<User> userForToken(String token) {
        if (token == null || token.isBlank()) return Optional.empty();
        Session s = sessions.get(token);
        if (s == null) return Optional.empty();
        if (Instant.now().isAfter(s.expires())) {
            sessions.remove(token);
            return Optional.empty();
        }
        return users.find(s.consumerNumber());
    }

    public void logout(String token) {
        if (token != null) sessions.remove(token);
    }

    private String newSession(String consumer) {
        Instant now = Instant.now();
        sessions.values().removeIf(s -> now.isAfter(s.expires()));
        byte[] raw = new byte[32];
        random.nextBytes(raw);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
        sessions.put(token, new Session(consumer, now.plus(SESSION_TTL)));
        return token;
    }

    private static String normalise(String s) { return s == null ? "" : s.trim().toUpperCase(Locale.ROOT); }
}
