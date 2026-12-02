/*
 * File:        AuthRepository.java
 * Project:     Scalable, a weight-tracking app (Option 3)
 * Course:      CS 499 Computer Science Capstone
 *              Southern New Hampshire University
 * Author:      Matthew Randall
 * Created:     November 12, 2026
 * Version:     1.0
 *
 * Description: What the login screen can ask of the account data: signing in and creating an
 *              account. SqliteAuthRepository is the version backed by the real database.
 */
package com.zybooks.randall_matthew_scalable;

import java.time.Duration;

/**
 * Account operations for the login screen.
 *
 * This is an interface, so the ViewModel only knows what it can ask for and not how the answer
 * is found. The app uses {@link SqliteAuthRepository}, and the unit tests use a fake that
 * answers instantly, so the login logic can be tested without a phone or a database.
 *
 * Both methods take the password as a char array and clear it when they are done, so the
 * caller hands over the array and should not use it afterward.
 *
 * @author Matthew Randall
 * @version 1.0
 */
public interface AuthRepository {

    /** The outcome of a sign-in attempt. */
    final class SignInResult {

        /** What happened. */
        public enum Status {
            /** The username and password matched. */
            SUCCESS,
            /** They didn't match. The same status is used for an unknown username. */
            INVALID,
            /** The account is locked by LoginThrottle, so the password wasn't checked. */
            LOCKED
        }

        private final Status status;
        private final long userId;
        private final Duration lockRemaining;

        /** Use the factory methods below instead of calling this directly. */
        private SignInResult(Status status, long userId, Duration lockRemaining) {
            this.status = status;
            this.userId = userId;
            this.lockRemaining = lockRemaining;
        }

        /**
         * @param userId the account that signed in
         * @return a successful result for that account
         */
        public static SignInResult success(long userId) {
            return new SignInResult(Status.SUCCESS, userId, Duration.ZERO);
        }

        /** @return a result for a username and password that don't match */
        public static SignInResult invalid() {
            return new SignInResult(Status.INVALID, UserDao.NO_USER, Duration.ZERO);
        }

        /**
         * @param remaining how long until the account can try again
         * @return a result for an account that is locked
         */
        public static SignInResult locked(Duration remaining) {
            return new SignInResult(Status.LOCKED, UserDao.NO_USER, remaining);
        }

        /** @return what happened */
        public Status getStatus() {
            return status;
        }

        /** @return the signed-in account's ID, or UserDao.NO_USER unless the status is SUCCESS */
        public long getUserId() {
            return userId;
        }

        /** @return how long until the account can try again, or zero unless LOCKED */
        public Duration getLockRemaining() {
            return lockRemaining;
        }
    }

    /**
     * Checks a username and password, applying login throttling.
     *
     * @param username the username, already trimmed and checked by InputValidator
     * @param password the password; cleared before this method's work finishes
     * @param callback receives the result
     */
    void signIn(String username, char[] password, RepositoryCallback<SignInResult> callback);

    /**
     * Creates a new account.
     *
     * @param username the username, already trimmed and checked by InputValidator
     * @param password the password, already checked by InputValidator; cleared when done
     * @param callback receives the new account's ID, or UserDao.NO_USER if the name is taken
     */
    void createAccount(String username, char[] password, RepositoryCallback<Long> callback);
}
