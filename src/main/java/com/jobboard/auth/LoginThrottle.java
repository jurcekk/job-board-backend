package com.jobboard.auth;

import com.jobboard.common.error.TooManyRequestsException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

/**
 * Slows down password guessing: after 5 wrong passwords for one email from one address within 15 minutes,
 * that pair has to wait until the oldest of them is 15 minutes old.
 * <p>
 * The key is email + client address, not the email alone: otherwise anyone could lock a person out of
 * their account by typing wrong passwords on purpose. BCrypt already makes each guess slow; this caps
 * how many guesses one machine gets.
 * <p>
 * Kept in memory, so it's per server and forgotten on restart: enough for one server. With several,
 * this would move to a shared store such as Redis.
 */
@Component
public class LoginThrottle {

    static final int MAX_FAILURES = 5;
    static final Duration WINDOW = Duration.ofMinutes(15);

    private final Map<String, Deque<Instant>> failures = new ConcurrentHashMap<>();
    private final Clock clock;

    public LoginThrottle(Clock clock) {
        this.clock = clock;
    }

    /** Throws 429 when this email and address have had too many wrong passwords lately. */
    public void check(String email, String clientAddress) {
        Deque<Instant> recent = failures.get(key(email, clientAddress));
        if (recent == null) {
            return;
        }
        Instant now = clock.instant();
        synchronized (recent) {
            forgetOld(recent, now);
            if (recent.size() >= MAX_FAILURES) {
                long seconds = Duration.between(now, recent.peekFirst().plus(WINDOW)).toSeconds();
                long minutes = Math.max(1, (seconds + 59) / 60); // rounded up
                throw new TooManyRequestsException(("Too many wrong passwords. Try again in %d minute%s, "
                        + "or reset your password.").formatted(minutes, minutes == 1 ? "" : "s"));
            }
        }
    }

    public void failed(String email, String clientAddress) {
        Deque<Instant> recent = failures.computeIfAbsent(key(email, clientAddress), key -> new ArrayDeque<>());
        synchronized (recent) {
            recent.addLast(clock.instant());
        }
    }

    public void succeeded(String email, String clientAddress) {
        failures.remove(key(email, clientAddress));
    }

    /** Every 5 minutes, so the map doesn't keep emails nobody tries any more. */
    @Scheduled(fixedDelay = 5, timeUnit = TimeUnit.MINUTES)
    void forgetOldFailures() {
        Instant now = clock.instant();
        failures.values().removeIf(recent -> {
            synchronized (recent) {
                forgetOld(recent, now);
                return recent.isEmpty();
            }
        });
    }

    /** For tests, which share one running application. */
    public void reset() {
        failures.clear();
    }

    private static void forgetOld(Deque<Instant> recent, Instant now) {
        while (!recent.isEmpty() && !recent.peekFirst().plus(WINDOW).isAfter(now)) {
            recent.removeFirst();
        }
    }

    private static String key(String email, String clientAddress) {
        return email + " " + clientAddress;
    }
}
