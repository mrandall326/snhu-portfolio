/*
 * File:        InputValidator.java
 * Project:     Scalable, a weight-tracking app (Option 3)
 * Course:      CS 499 Computer Science Capstone
 *              Southern New Hampshire University
 * Author:      Matthew Randall
 * Created:     November 9, 2026
 * Version:     1.0
 *
 * Description: Every rule for what a user may type into Scalable, kept in one place so that
 *              each screen checks input the same way before anything reaches the database.
 */
package com.zybooks.randall_matthew_scalable;

import java.time.LocalDate;

/**
 * The single source of truth for Scalable's input rules.
 *
 * Before this class, each screen kept its own copy of the rules. The 50 to 700 pound range was
 * written separately in WeightEntryDialogFragment and GoalFragment, the username and password
 * minimums lived in LoginFragment, and the phone number check sat in SmsNotifier. If one copy
 * changed, nothing made the others follow. Now every screen asks this class, so a rule changes
 * in one line and every screen picks it up.
 *
 * Every check returns a {@link Result} instead of a true or false, so the screen can show a
 * message that says exactly what is wrong. The class has no Android code in it, so all of its
 * rules are unit tested on the computer in InputValidatorTest.
 *
 * @author Matthew Randall
 * @version 1.0
 */
public final class InputValidator {

    /** Lowest believable adult weigh-in or goal, in pounds. Catches typos like 19.7. */
    public static final float MIN_WEIGHT = 50f;

    /** Highest believable adult weigh-in or goal, in pounds. Catches typos like 1974. */
    public static final float MAX_WEIGHT = 700f;

    /** Shortest username a new account may use. */
    public static final int MIN_USERNAME_LENGTH = 3;

    /** Longest username a new account may use, so a name always fits on screen. */
    public static final int MAX_USERNAME_LENGTH = 32;

    /** Shortest password a new account may use. */
    public static final int MIN_PASSWORD_LENGTH = 8;

    /**
     * Longest password the app will hash. Hashing is deliberately slow, so without an upper
     * limit, a pasted block of text could tie up the hashing thread. 128 characters is far more
     * than any password manager produces by default.
     */
    public static final int MAX_PASSWORD_LENGTH = 128;

    /** The outcome of a check. Screens turn each one into a message for the user. */
    public enum Result {
        /** The input follows every rule. */
        VALID,
        /** Nothing was entered. */
        EMPTY,
        /** The text could not be read as a number. */
        NOT_A_NUMBER,
        /** The number is outside the allowed range. */
        OUT_OF_RANGE,
        /** The text is shorter than the minimum length. */
        TOO_SHORT,
        /** The text is longer than the maximum length. */
        TOO_LONG,
        /** The date has not happened yet. */
        IN_FUTURE,
        /** A phone number was started but does not have exactly 10 digits. */
        INCOMPLETE
    }

    private InputValidator() {
        // Utility class; not meant to be created.
    }

    // ---------------------------------------------------------------------------------------
    // Weights (weigh-ins and goals share the same range)
    // ---------------------------------------------------------------------------------------

    /**
     * Reads a typed weight as a number.
     *
     * @param text the weight as typed, or null
     * @return the weight, or null if the field is empty or does not hold a usable number
     */
    public static Float parseWeight(String text) {
        if (text == null || text.trim().isEmpty()) {
            return null;
        }
        try {
            float value = Float.parseFloat(text.trim());
            // Java's parser accepts the words "NaN" and "Infinity". Neither is a weight, and NaN
            // would slip past a plain range check because every comparison with it is false.
            return Float.isFinite(value) ? value : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /**
     * Checks a typed weigh-in or goal against the allowed range.
     *
     * @param text the weight as typed, or null
     * @return VALID, EMPTY, NOT_A_NUMBER, or OUT_OF_RANGE
     */
    public static Result checkWeight(String text) {
        if (text == null || text.trim().isEmpty()) {
            return Result.EMPTY;
        }
        Float weight = parseWeight(text);
        if (weight == null) {
            return Result.NOT_A_NUMBER;
        }
        return checkWeight(weight);
    }

    /**
     * Checks a weight that is already a number, such as one passed between screens.
     *
     * @param weight the weight in pounds
     * @return VALID or OUT_OF_RANGE
     */
    public static Result checkWeight(float weight) {
        if (!Float.isFinite(weight) || weight < MIN_WEIGHT || weight > MAX_WEIGHT) {
            return Result.OUT_OF_RANGE;
        }
        return Result.VALID;
    }

    /**
     * Rounds a weight to one decimal place, matching how weights are shown everywhere.
     *
     * @param weight the weight in pounds
     * @return the weight rounded to the nearest tenth of a pound
     */
    public static float roundWeight(float weight) {
        return Math.round(weight * 10f) / 10f;
    }

    // ---------------------------------------------------------------------------------------
    // Dates
    // ---------------------------------------------------------------------------------------

    /**
     * Checks a weigh-in date. The date picker already blocks future days, but the check is
     * repeated here so a date that arrives some other way, such as a restored screen after the
     * phone's clock changed, is still caught before it is saved.
     *
     * @param date  the weigh-in date, or null
     * @param today today's date, passed in so tests can choose it
     * @return VALID, EMPTY, or IN_FUTURE
     */
    public static Result checkEntryDate(LocalDate date, LocalDate today) {
        if (date == null) {
            return Result.EMPTY;
        }
        return date.isAfter(today) ? Result.IN_FUTURE : Result.VALID;
    }

    // ---------------------------------------------------------------------------------------
    // Accounts
    // ---------------------------------------------------------------------------------------

    /**
     * Checks the username for a new account.
     *
     * @param username the username, already trimmed, or null
     * @return VALID, EMPTY, TOO_SHORT, or TOO_LONG
     */
    public static Result checkNewUsername(String username) {
        if (username == null || username.isEmpty()) {
            return Result.EMPTY;
        }
        if (username.length() < MIN_USERNAME_LENGTH) {
            return Result.TOO_SHORT;
        }
        if (username.length() > MAX_USERNAME_LENGTH) {
            return Result.TOO_LONG;
        }
        return Result.VALID;
    }

    /**
     * Checks the password for a new account. Only the length is passed in, so the password
     * itself never has to be turned into a String, which can't be wiped from memory.
     *
     * @param passwordLength the number of characters typed
     * @return VALID, EMPTY, TOO_SHORT, or TOO_LONG
     */
    public static Result checkNewPassword(int passwordLength) {
        if (passwordLength <= 0) {
            return Result.EMPTY;
        }
        if (passwordLength < MIN_PASSWORD_LENGTH) {
            return Result.TOO_SHORT;
        }
        if (passwordLength > MAX_PASSWORD_LENGTH) {
            return Result.TOO_LONG;
        }
        return Result.VALID;
    }

    /**
     * Checks a sign-in attempt before any hashing starts. Sign-in is looser than account
     * creation on purpose: accounts made before a rule changed must still be able to sign in,
     * so only the empty and oversized cases are refused here.
     *
     * @param username       the username, already trimmed, or null
     * @param passwordLength the number of characters typed
     * @return true if the attempt is worth checking against the database
     */
    public static boolean isValidLogin(String username, int passwordLength) {
        return username != null
                && !username.isEmpty()
                && passwordLength > 0
                && passwordLength <= MAX_PASSWORD_LENGTH;
    }

    // ---------------------------------------------------------------------------------------
    // Phone numbers for goal texts
    // ---------------------------------------------------------------------------------------

    /**
     * Reduces a typed phone number to plain digits if it is a complete U.S. number.
     * Formatting characters like parentheses, spaces, and dashes are ignored, and a leading
     * country code of 1 is allowed and dropped, so "(555) 123-4567" and "1 555-123-4567" both
     * come back as "5551234567". Anything shorter or longer comes back empty, so an incomplete
     * number is never saved or texted.
     *
     * @param typed the phone number as the user typed it, or null
     * @return the 10-digit number, or an empty string if it isn't a complete number
     */
    public static String toValidPhone(String typed) {
        if (typed == null) {
            return "";
        }
        String digits = typed.replaceAll("\\D", "");
        if (digits.length() == 11 && digits.startsWith("1")) {
            digits = digits.substring(1);
        }
        return digits.length() == 10 ? digits : "";
    }

    /**
     * Checks a typed phone number. An empty field is allowed, since it means the user hasn't
     * entered a number yet, and the text notification screen asks for one separately.
     *
     * @param typed the phone number as the user typed it, or null
     * @return VALID, EMPTY, or INCOMPLETE
     */
    public static Result checkPhone(String typed) {
        if (typed == null || typed.trim().isEmpty()) {
            return Result.EMPTY;
        }
        return toValidPhone(typed).isEmpty() ? Result.INCOMPLETE : Result.VALID;
    }
}
