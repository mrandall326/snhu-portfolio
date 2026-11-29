/*
 * File:        InputValidatorTest.java
 * Project:     Scalable, a weight-tracking app (Option 3)
 * Course:      CS 499 Computer Science Capstone
 *              Southern New Hampshire University
 * Author:      Matthew Randall
 * Created:     November 9, 2026
 * Version:     1.0
 *
 * Description: Unit tests for InputValidator, covering weights, dates, account fields, and
 *              phone numbers.
 */
package com.zybooks.randall_matthew_scalable;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.zybooks.randall_matthew_scalable.InputValidator.Result;

import org.junit.Test;

import java.time.LocalDate;

/**
 * Tests InputValidator. It has no Android code in it, so these tests run on the computer without
 * needing a device or emulator. The phone number tests were moved here from SmsNotifierTest
 * along with the check itself.
 *
 * @author Matthew Randall
 * @version 1.0
 */
public class InputValidatorTest {

    // ---------------------------------------------------------------------------------------
    // Weights
    // ---------------------------------------------------------------------------------------

    @Test
    public void weightInsideTheRangeIsValid() {
        assertEquals(Result.VALID, InputValidator.checkWeight("197.4"));
        assertEquals(Result.VALID, InputValidator.checkWeight(" 185 "));
    }

    @Test
    public void rangeLimitsThemselvesAreValid() {
        assertEquals(Result.VALID, InputValidator.checkWeight("50"));
        assertEquals(Result.VALID, InputValidator.checkWeight("700"));
    }

    @Test
    public void weightOutsideTheRangeIsRejected() {
        assertEquals(Result.OUT_OF_RANGE, InputValidator.checkWeight("49.9"));
        assertEquals(Result.OUT_OF_RANGE, InputValidator.checkWeight("1974"));
        assertEquals(Result.OUT_OF_RANGE, InputValidator.checkWeight("-180"));
    }

    @Test
    public void emptyWeightIsReportedAsEmpty() {
        assertEquals(Result.EMPTY, InputValidator.checkWeight(""));
        assertEquals(Result.EMPTY, InputValidator.checkWeight("   "));
        assertEquals(Result.EMPTY, InputValidator.checkWeight((String) null));
    }

    @Test
    public void textThatIsNotANumberIsRejected() {
        assertEquals(Result.NOT_A_NUMBER, InputValidator.checkWeight("abc"));
        assertEquals(Result.NOT_A_NUMBER, InputValidator.checkWeight("18.5.2"));
    }

    @Test
    public void nanAndInfinityAreNotWeights() {
        // Float.parseFloat accepts these words. NaN would pass a plain "less than 50 or more than
        // 700" check, because every comparison with NaN is false.
        assertNull(InputValidator.parseWeight("NaN"));
        assertNull(InputValidator.parseWeight("Infinity"));
        assertEquals(Result.NOT_A_NUMBER, InputValidator.checkWeight("NaN"));
        assertEquals(Result.OUT_OF_RANGE, InputValidator.checkWeight(Float.NaN));
    }

    @Test
    public void weightsRoundToOneDecimalPlace() {
        assertEquals(197.4f, InputValidator.roundWeight(197.44f), 0.0001f);
        assertEquals(197.5f, InputValidator.roundWeight(197.46f), 0.0001f);
    }

    // ---------------------------------------------------------------------------------------
    // Dates
    // ---------------------------------------------------------------------------------------

    @Test
    public void todayAndPastDatesAreValid() {
        LocalDate today = LocalDate.of(2026, 11, 9);
        assertEquals(Result.VALID, InputValidator.checkEntryDate(today, today));
        assertEquals(Result.VALID, InputValidator.checkEntryDate(today.minusYears(3), today));
    }

    @Test
    public void futureDateIsRejected() {
        LocalDate today = LocalDate.of(2026, 11, 9);
        assertEquals(Result.IN_FUTURE, InputValidator.checkEntryDate(today.plusDays(1), today));
    }

    @Test
    public void missingDateIsReportedAsEmpty() {
        assertEquals(Result.EMPTY, InputValidator.checkEntryDate(null, LocalDate.of(2026, 11, 9)));
    }

    // ---------------------------------------------------------------------------------------
    // Accounts
    // ---------------------------------------------------------------------------------------

    @Test
    public void usernameLengthLimitsAreEnforced() {
        assertEquals(Result.EMPTY, InputValidator.checkNewUsername(""));
        assertEquals(Result.TOO_SHORT, InputValidator.checkNewUsername("ab"));
        assertEquals(Result.VALID, InputValidator.checkNewUsername("abc"));
        assertEquals(Result.VALID, InputValidator.checkNewUsername(repeat('a', 32)));
        assertEquals(Result.TOO_LONG, InputValidator.checkNewUsername(repeat('a', 33)));
    }

    @Test
    public void passwordLengthLimitsAreEnforced() {
        assertEquals(Result.EMPTY, InputValidator.checkNewPassword(0));
        assertEquals(Result.TOO_SHORT, InputValidator.checkNewPassword(7));
        assertEquals(Result.VALID, InputValidator.checkNewPassword(8));
        assertEquals(Result.VALID, InputValidator.checkNewPassword(128));
        assertEquals(Result.TOO_LONG, InputValidator.checkNewPassword(129));
    }

    @Test
    public void signInOnlyRefusesEmptyOrOversizedInput() {
        assertTrue(InputValidator.isValidLogin("matt", 12));
        // A short password is still allowed at sign-in, so the check doesn't reveal the rules
        // and accounts made before a rule change can still get in.
        assertTrue(InputValidator.isValidLogin("ab", 3));
        assertFalse(InputValidator.isValidLogin("", 12));
        assertFalse(InputValidator.isValidLogin(null, 12));
        assertFalse(InputValidator.isValidLogin("matt", 0));
        assertFalse(InputValidator.isValidLogin("matt", 129));
    }

    // ---------------------------------------------------------------------------------------
    // Phone numbers
    // ---------------------------------------------------------------------------------------

    @Test
    public void formattedNumberIsReducedToDigits() {
        assertEquals("5551234567", InputValidator.toValidPhone("(555) 123-4567"));
    }

    @Test
    public void leadingCountryCodeIsDropped() {
        assertEquals("5551234567", InputValidator.toValidPhone("1 555-123-4567"));
        assertEquals("5551234567", InputValidator.toValidPhone("+1 555-123-4567"));
    }

    @Test
    public void incompleteOrOverlongNumbersAreRejected() {
        assertEquals("", InputValidator.toValidPhone("555-1234"));
        // Eleven digits that don't start with the country code 1 can't be a U.S. number.
        assertEquals("", InputValidator.toValidPhone("55512345678"));
        assertEquals("", InputValidator.toValidPhone(null));
    }

    @Test
    public void phoneCheckSeparatesEmptyFromIncomplete() {
        assertEquals(Result.EMPTY, InputValidator.checkPhone(""));
        assertEquals(Result.INCOMPLETE, InputValidator.checkPhone("555-12"));
        assertEquals(Result.VALID, InputValidator.checkPhone("(555) 123-4567"));
    }

    private static String repeat(char c, int count) {
        StringBuilder builder = new StringBuilder(count);
        for (int i = 0; i < count; i++) {
            builder.append(c);
        }
        return builder.toString();
    }
}
