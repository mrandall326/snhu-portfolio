/*
 * File:        LoginViewModel.java
 * Project:     Scalable, a weight-tracking app (Option 3)
 * Course:      CS 499 Computer Science Capstone
 *              Southern New Hampshire University
 * Author:      Matthew Randall
 * Created:     November 12, 2026
 * Version:     1.0
 *
 * Description: Holds the login screen's state and does its work: checking input, signing in
 *              through AuthRepository, and creating accounts.
 */
package com.zybooks.randall_matthew_scalable;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import java.util.Arrays;

/**
 * The ViewModel behind LoginFragment.
 *
 * The fragment only reads what was typed, passes it here, and shows what comes back. This class
 * checks the input with InputValidator, sends it to AuthRepository, and reports the outcome
 * through LiveData:
 * <ul>
 *   <li>{@link #isBusy()} is true while a check is running, so the screen can lock its fields.</li>
 *   <li>{@link #getMessage()} carries a problem to show under the password field.</li>
 *   <li>{@link #getSignedIn()} carries the account ID once a sign-in or new account succeeds.</li>
 * </ul>
 *
 * Because the ViewModel outlives the fragment, a sign-in that is still running when the phone
 * is rotated finishes and is shown on the rebuilt screen. In the original app, that result was
 * thrown away and the user had to try again.
 *
 * @author Matthew Randall
 * @version 1.0
 */
public class LoginViewModel extends ViewModel {

    /** A problem to show under the password field. */
    public static final class Message {

        /** Which problem it is. The screen picks the wording. */
        public enum Type {
            /** Username and password don't match. Also used for unknown usernames. */
            MISMATCH,
            /** Too many failed attempts; see getLockMinutes. */
            LOCKED,
            /** A new username is empty or shorter than the minimum. */
            USERNAME_SHORT,
            /** A new username is longer than the maximum. */
            USERNAME_LONG,
            /** A new password is empty or shorter than the minimum. */
            PASSWORD_SHORT,
            /** A new password is longer than the maximum. */
            PASSWORD_LONG,
            /** The username already has an account; see getUsername. */
            TAKEN,
            /** Something went wrong saving or reading the database. */
            ERROR
        }

        private final Type type;
        private final String username;
        private final long lockMinutes;

        /**
         * @param type        which problem it is
         * @param username    the username the message is about
         * @param lockMinutes minutes until the account can try again, for LOCKED
         */
        Message(Type type, String username, long lockMinutes) {
            this.type = type;
            this.username = username;
            this.lockMinutes = lockMinutes;
        }

        /** @return which problem it is */
        public Type getType() {
            return type;
        }

        /** @return the username the message is about, for TAKEN */
        public String getUsername() {
            return username;
        }

        /** @return whole minutes until the account can try again, for LOCKED, rounded up */
        public long getLockMinutes() {
            return lockMinutes;
        }
    }

    /** A successful sign-in or new account. */
    public static final class SignedIn {
        private final long userId;
        private final String newAccountName;

        /**
         * @param userId         the signed-in account's ID
         * @param newAccountName the username if the account was just created, or null
         */
        SignedIn(long userId, String newAccountName) {
            this.userId = userId;
            this.newAccountName = newAccountName;
        }

        /** @return the signed-in account's ID */
        public long getUserId() {
            return userId;
        }

        /** @return the username if this account was just created, or null for a sign-in */
        public String getNewAccountName() {
            return newAccountName;
        }
    }

    private final AuthRepository authRepository;

    private final MutableLiveData<Boolean> busy = new MutableLiveData<>(false);
    private final MutableLiveData<Event<Message>> message = new MutableLiveData<>();
    private final MutableLiveData<Event<SignedIn>> signedIn = new MutableLiveData<>();

    /** @param authRepository where accounts are checked and created */
    public LoginViewModel(AuthRepository authRepository) {
        this.authRepository = authRepository;
    }

    /** @return true while a sign-in or new account is being checked */
    public LiveData<Boolean> isBusy() {
        return busy;
    }

    /** @return problems to show under the password field */
    public LiveData<Event<Message>> getMessage() {
        return message;
    }

    /** @return successful sign-ins and new accounts */
    public LiveData<Event<SignedIn>> getSignedIn() {
        return signedIn;
    }

    /**
     * Signs in. The password array is handed over and cleared once the check is done.
     *
     * @param username the username, already trimmed
     * @param password the password as typed
     */
    public void signIn(String username, char[] password) {
        if (Boolean.TRUE.equals(busy.getValue())) {
            Arrays.fill(password, '\0');
            return;
        }
        // An empty or oversized attempt gets the same answer as a wrong password, so this check
        // doesn't reveal anything an attacker couldn't learn from a normal failed sign-in.
        if (!InputValidator.isValidLogin(username, password.length)) {
            Arrays.fill(password, '\0');
            message.setValue(new Event<>(new Message(Message.Type.MISMATCH, username, 0)));
            return;
        }
        busy.setValue(true);
        authRepository.signIn(username, password, new RepositoryCallback<AuthRepository.SignInResult>() {
            @Override
            public void onSuccess(AuthRepository.SignInResult result) {
                busy.postValue(false);
                switch (result.getStatus()) {
                    case SUCCESS:
                        signedIn.postValue(new Event<>(new SignedIn(result.getUserId(), null)));
                        break;
                    case LOCKED:
                        message.postValue(new Event<>(new Message(Message.Type.LOCKED, username,
                                minutesRoundedUp(result.getLockRemaining().getSeconds()))));
                        break;
                    case INVALID:
                    default:
                        message.postValue(new Event<>(new Message(Message.Type.MISMATCH, username, 0)));
                        break;
                }
            }

            @Override
            public void onError(Exception error) {
                RepositoryCallback.super.onError(error);
                busy.postValue(false);
                message.postValue(new Event<>(new Message(Message.Type.ERROR, username, 0)));
            }
        });
    }

    /**
     * Creates an account after checking the username and password against the account rules.
     * The password array is handed over and cleared once the work is done.
     *
     * @param username the username, already trimmed
     * @param password the password as typed
     */
    public void createAccount(String username, char[] password) {
        if (Boolean.TRUE.equals(busy.getValue())) {
            Arrays.fill(password, '\0');
            return;
        }
        Message.Type problem = accountProblem(username, password.length);
        if (problem != null) {
            Arrays.fill(password, '\0');
            message.setValue(new Event<>(new Message(problem, username, 0)));
            return;
        }
        busy.setValue(true);
        authRepository.createAccount(username, password, new RepositoryCallback<Long>() {
            @Override
            public void onSuccess(Long userId) {
                busy.postValue(false);
                if (userId == null || userId == UserDao.NO_USER) {
                    message.postValue(new Event<>(new Message(Message.Type.TAKEN, username, 0)));
                } else {
                    signedIn.postValue(new Event<>(new SignedIn(userId, username)));
                }
            }

            @Override
            public void onError(Exception error) {
                RepositoryCallback.super.onError(error);
                busy.postValue(false);
                message.postValue(new Event<>(new Message(Message.Type.ERROR, username, 0)));
            }
        });
    }

    /**
     * @return the first rule a new account breaks, or null if it follows them all
     */
    private static Message.Type accountProblem(String username, int passwordLength) {
        switch (InputValidator.checkNewUsername(username)) {
            case EMPTY:
            case TOO_SHORT:
                return Message.Type.USERNAME_SHORT;
            case TOO_LONG:
                return Message.Type.USERNAME_LONG;
            default:
                break;
        }
        switch (InputValidator.checkNewPassword(passwordLength)) {
            case EMPTY:
            case TOO_SHORT:
                return Message.Type.PASSWORD_SHORT;
            case TOO_LONG:
                return Message.Type.PASSWORD_LONG;
            default:
                return null;
        }
    }

    /** Turns seconds into whole minutes, rounding up so "30 seconds left" reads as 1 minute. */
    static long minutesRoundedUp(long seconds) {
        return Math.max(1L, (seconds + 59L) / 60L);
    }
}
