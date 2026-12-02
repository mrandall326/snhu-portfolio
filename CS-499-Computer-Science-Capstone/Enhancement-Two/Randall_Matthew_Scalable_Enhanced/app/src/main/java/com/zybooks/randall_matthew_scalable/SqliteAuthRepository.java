/*
 * File:        SqliteAuthRepository.java
 * Project:     Scalable, a weight-tracking app (Option 3)
 * Course:      CS 499 Computer Science Capstone
 *              Southern New Hampshire University
 * Author:      Matthew Randall
 * Created:     November 12, 2026
 * Version:     1.0
 *
 * Description: Signs users in and creates accounts against the SQLite database, with login
 *              throttling, all on the background database thread.
 */
package com.zybooks.randall_matthew_scalable;

import java.time.Clock;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.Executor;

/**
 * The real AuthRepository, backed by UserDao and protected by LoginThrottle.
 *
 * A sign-in follows the flow in the enhancement plan:
 * <ol>
 *   <li>Look up the account and its throttling state.</li>
 *   <li>If the account is locked, refuse right away without checking the password.</li>
 *   <li>Check the password. On a match, clear the throttling state and report success.</li>
 *   <li>On a mismatch, record the failure, which may lock the account, and report it.</li>
 * </ol>
 *
 * Two details keep the result from revealing whether a username exists:
 * <ul>
 *   <li>A wrong password and an unknown username both come back as INVALID.</li>
 *   <li>An unknown username still runs one full password hash, against a placeholder, so it
 *       takes as long as a real account's check. Without this, a fast "no" would give away
 *       that the name isn't registered.</li>
 * </ul>
 * Unknown usernames are also throttled, in memory, so guessing at names gets locked out the
 * same way guessing at a real account's password does.
 *
 * @author Matthew Randall
 * @version 1.0
 */
public class SqliteAuthRepository extends SqliteRepository implements AuthRepository {

    /**
     * A throwaway password hashed once, the first time it is needed, and used to make checks for
     * unknown usernames take as long as checks for real ones. It can never match a real login,
     * because the comparison only runs when no account was found.
     */
    private static volatile String placeholderHash;

    private final UserDao userDao;
    private final LoginThrottle throttle;

    /**
     * Throttling state for usernames that don't belong to any account, keyed by lowercase name.
     * Only the database thread touches it, so it needs no locking. It is not saved, so it
     * resets when the app's process ends; real accounts keep theirs in the database.
     */
    private final Map<String, LoginThrottle.State> unknownUsers = new HashMap<>();

    /**
     * @param userDao the users table
     * @param clock   where the current time comes from; the app passes Clock.systemUTC()
     */
    public SqliteAuthRepository(UserDao userDao, Clock clock) {
        super();
        this.userDao = userDao;
        this.throttle = new LoginThrottle(clock);
    }

    /**
     * @param userDao  the users table
     * @param clock    where the current time comes from
     * @param executor where the work runs; the instrumented tests run it in place
     */
    SqliteAuthRepository(UserDao userDao, Clock clock, Executor executor) {
        super(executor);
        this.userDao = userDao;
        this.throttle = new LoginThrottle(clock);
    }

    @Override
    public void signIn(String username, char[] password, RepositoryCallback<SignInResult> callback) {
        run(() -> {
            try {
                return checkSignIn(username, password);
            } finally {
                // The password is wiped whether the check succeeded, failed, or threw.
                Arrays.fill(password, '\0');
            }
        }, callback);
    }

    @Override
    public void createAccount(String username, char[] password, RepositoryCallback<Long> callback) {
        run(() -> {
            try {
                // The ViewModel checks these first, but the rules are checked again here so no
                // other caller can create an account that breaks them.
                if (InputValidator.checkNewUsername(username) != InputValidator.Result.VALID
                        || InputValidator.checkNewPassword(password.length)
                        != InputValidator.Result.VALID) {
                    throw new IllegalArgumentException("Username or password breaks the account rules");
                }
                return userDao.createAccount(username, password);
            } finally {
                Arrays.fill(password, '\0');
            }
        }, callback);
    }

    /** The sign-in flow itself. Runs on the database thread. */
    private SignInResult checkSignIn(String username, char[] password) {
        UserDao.LoginRecord record = userDao.findLoginRecord(username);
        if (record == null) {
            return checkUnknownUser(username, password);
        }

        LoginThrottle.State state = record.getThrottleState();
        if (throttle.isLocked(state)) {
            return SignInResult.locked(throttle.remaining(state));
        }

        if (PasswordHasher.verify(password, record.getPasswordHash())) {
            userDao.saveLoginState(record.getUserId(), throttle.recordSuccess());
            return SignInResult.success(record.getUserId());
        }

        LoginThrottle.State next = throttle.recordFailure(state);
        userDao.saveLoginState(record.getUserId(), next);
        // On the attempt that triggers a lockout, say so right away rather than waiting for the
        // next try, so the user knows to stop.
        return throttle.isLocked(next)
                ? SignInResult.locked(throttle.remaining(next))
                : SignInResult.invalid();
    }

    /** Handles a username with no account, so it looks and behaves like a wrong password. */
    private SignInResult checkUnknownUser(String username, char[] password) {
        String key = username.toLowerCase(Locale.ROOT);
        LoginThrottle.State state = unknownUsers.getOrDefault(key, LoginThrottle.State.CLEAR);
        if (throttle.isLocked(state)) {
            return SignInResult.locked(throttle.remaining(state));
        }

        // Spend the same time a real check would. The result is ignored on purpose.
        PasswordHasher.verify(password, placeholderHash());

        LoginThrottle.State next = throttle.recordFailure(state);
        unknownUsers.put(key, next);
        return throttle.isLocked(next)
                ? SignInResult.locked(throttle.remaining(next))
                : SignInResult.invalid();
    }

    /** @return the placeholder hash, creating it the first time */
    private static String placeholderHash() {
        String hash = placeholderHash;
        if (hash == null) {
            char[] throwaway = "placeholder-for-unknown-users".toCharArray();
            hash = PasswordHasher.hash(throwaway);
            Arrays.fill(throwaway, '\0');
            placeholderHash = hash;
        }
        return hash;
    }
}
