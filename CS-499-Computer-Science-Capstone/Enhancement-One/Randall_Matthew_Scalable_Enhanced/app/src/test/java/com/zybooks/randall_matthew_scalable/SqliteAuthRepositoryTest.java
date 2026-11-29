/*
 * File:        SqliteAuthRepositoryTest.java
 * Project:     Scalable, a weight-tracking app (Option 3)
 * Course:      CS 499 Computer Science Capstone
 *              Southern New Hampshire University
 * Author:      Matthew Randall
 * Created:     November 12, 2026
 * Version:     1.0
 *
 * Description: Unit tests for the sign-in flow in SqliteAuthRepository, using an in-memory
 *              stand-in for the users table and a test clock.
 */
package com.zybooks.randall_matthew_scalable;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

import com.zybooks.randall_matthew_scalable.AuthRepository.SignInResult;

import org.junit.Before;
import org.junit.Test;

import java.time.Duration;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Tests the sign-in flow: correct and wrong passwords, lockouts, unknown usernames, and that the
 * password array is always wiped.
 *
 * The repository runs its work through an executor, and these tests pass one that runs the work
 * in place, so each call has finished by the time it returns. The users table is replaced with
 * an in-memory map, and the real PasswordHasher and LoginThrottle are used, so these tests check
 * the same code the app runs.
 *
 * @author Matthew Randall
 * @version 1.0
 */
public class SqliteAuthRepositoryTest {

    private static final String PASSWORD = "correct horse";

    /** A users table kept in memory. Only the methods sign-in uses are replaced. */
    private static final class InMemoryUserDao extends UserDao {
        private final Map<String, Long> ids = new HashMap<>();
        private final Map<Long, String> hashes = new HashMap<>();
        private final Map<Long, LoginThrottle.State> states = new HashMap<>();

        InMemoryUserDao() {
            super((ScalableDatabase) null);
        }

        long addUser(String username, String password) {
            long id = ids.size() + 1L;
            ids.put(username.toLowerCase(Locale.ROOT), id);
            hashes.put(id, PasswordHasher.hash(password.toCharArray()));
            states.put(id, LoginThrottle.State.CLEAR);
            return id;
        }

        LoginThrottle.State stateOf(long id) {
            return states.get(id);
        }

        @Override
        public LoginRecord findLoginRecord(String username) {
            Long id = ids.get(username.toLowerCase(Locale.ROOT));
            return id == null ? null : new LoginRecord(id, hashes.get(id), states.get(id));
        }

        @Override
        public void saveLoginState(long userId, LoginThrottle.State state) {
            states.put(userId, state);
        }
    }

    /** Keeps the last result a callback received. */
    private static final class Capture implements RepositoryCallback<SignInResult> {
        SignInResult result;

        @Override
        public void onSuccess(SignInResult value) {
            result = value;
        }

        @Override
        public void onError(Exception error) {
            throw new AssertionError("Sign-in should not fail with an error", error);
        }
    }

    private InMemoryUserDao userDao;
    private MutableClock clock;
    private SqliteAuthRepository repository;
    private long mattId;

    @Before
    public void setUp() {
        userDao = new InMemoryUserDao();
        clock = new MutableClock();
        repository = new SqliteAuthRepository(userDao, clock, Runnable::run);
        mattId = userDao.addUser("matt", PASSWORD);
    }

    private SignInResult signIn(String username, String password) {
        Capture capture = new Capture();
        repository.signIn(username, password.toCharArray(), capture);
        assertNotNull("The callback should have been called", capture.result);
        return capture.result;
    }

    private void failTimes(String username, int times) {
        for (int i = 0; i < times; i++) {
            signIn(username, "wrong password");
        }
    }

    @Test
    public void correctPasswordSignsIn() {
        SignInResult result = signIn("matt", PASSWORD);
        assertEquals(SignInResult.Status.SUCCESS, result.getStatus());
        assertEquals(mattId, result.getUserId());
    }

    @Test
    public void usernameMatchIgnoresCapitalization() {
        assertEquals(SignInResult.Status.SUCCESS, signIn("Matt", PASSWORD).getStatus());
    }

    @Test
    public void wrongPasswordIsInvalidAndCounted() {
        assertEquals(SignInResult.Status.INVALID, signIn("matt", "wrong password").getStatus());
        assertEquals(1, userDao.stateOf(mattId).getFailedAttempts());
    }

    @Test
    public void fifthWrongPasswordLocksTheAccount() {
        failTimes("matt", LoginThrottle.MAX_ATTEMPTS - 1);
        SignInResult result = signIn("matt", "wrong password");
        assertEquals(SignInResult.Status.LOCKED, result.getStatus());
        assertEquals(LoginThrottle.BASE_LOCKOUT, result.getLockRemaining());
    }

    @Test
    public void lockedAccountRefusesEvenTheCorrectPassword() {
        failTimes("matt", LoginThrottle.MAX_ATTEMPTS);
        clock.advance(Duration.ofSeconds(30));
        SignInResult result = signIn("matt", PASSWORD);
        assertEquals(SignInResult.Status.LOCKED, result.getStatus());
        assertEquals(Duration.ofSeconds(30), result.getLockRemaining());
    }

    @Test
    public void correctPasswordWorksAgainAfterTheLockoutEnds() {
        failTimes("matt", LoginThrottle.MAX_ATTEMPTS);
        clock.advance(LoginThrottle.BASE_LOCKOUT);
        assertEquals(SignInResult.Status.SUCCESS, signIn("matt", PASSWORD).getStatus());
        // A successful sign-in clears the record, so the next lockout starts back at the base.
        assertEquals(0, userDao.stateOf(mattId).getLockoutCount());
    }

    @Test
    public void unknownUsernameLooksLikeAWrongPassword() {
        SignInResult result = signIn("nobody", PASSWORD);
        assertEquals(SignInResult.Status.INVALID, result.getStatus());
        assertEquals(UserDao.NO_USER, result.getUserId());
    }

    @Test
    public void unknownUsernamesAreThrottledToo() {
        failTimes("nobody", LoginThrottle.MAX_ATTEMPTS - 1);
        assertEquals(SignInResult.Status.LOCKED, signIn("nobody", "guess").getStatus());
        // Guessing at one made-up name doesn't lock out a real account.
        assertEquals(SignInResult.Status.SUCCESS, signIn("matt", PASSWORD).getStatus());
    }

    @Test
    public void passwordArrayIsWipedAfterTheCheck() {
        char[] password = PASSWORD.toCharArray();
        repository.signIn("matt", password, new Capture());
        assertArrayEquals(new char[PASSWORD.length()], password);

        char[] wrong = "wrong password".toCharArray();
        repository.signIn("nobody", wrong, new Capture());
        assertArrayEquals(new char["wrong password".length()], wrong);
    }
}
