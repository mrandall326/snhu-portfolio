/*
 * File:        SmsNotifier.java
 * Project:     Scalable, a weight-tracking app (Option 3)
 * Course:      CS 360 Mobile Architecture and Programming
 *              Southern New Hampshire University
 * Author:      Matthew Randall
 * Created:     October 1, 2026
 * Updated:     November 12, 2026 (CS 499 Computer Science Capstone)
 * Version:     3.0
 *
 * Description: Checks every condition for sending the goal text (hardware, setting, number,
 *              and permission) and sends it.
 */
package com.zybooks.randall_matthew_scalable;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.telephony.SmsManager;

import androidx.core.content.ContextCompat;

/**
 * Everything Scalable needs to check before it sends a goal text, kept in one place.
 *
 * A text is only sent when all four of these are true: the device can send SMS at all, the
 * user turned the setting on, the user entered a complete phone number, and Android currently
 * grants the SEND_SMS permission. The permission is checked again right before every send,
 * because the user can revoke it in Android settings at any time. If any check fails, nothing is
 * sent and the app carries on normally, showing the goal message on screen instead.
 *
 * The user's setting and phone number are stored per user in the users table. They are read
 * through SettingsRepository on the background thread and passed in here as an SmsSettings, so
 * this class never touches the database itself. What is left here are the checks that belong to
 * the phone (hardware and permission) and the send.
 *
 * @author Matthew Randall
 * @version 3.0
 */
public final class SmsNotifier {

    private SmsNotifier() {
        // Utility class; not meant to be created.
    }

    /**
     * Checks whether this device has the hardware to send text messages. Phones do, but many
     * tablets don't.
     *
     * @param context any context in the app
     * @return true if the device can send SMS
     */
    public static boolean deviceSupportsSms(Context context) {
        return context.getPackageManager().hasSystemFeature(PackageManager.FEATURE_TELEPHONY_MESSAGING);
    }

    /**
     * Checks whether the user currently grants the SEND_SMS permission.
     *
     * @param context any context in the app
     * @return true if the permission is granted right now
     */
    public static boolean hasPermission(Context context) {
        return ContextCompat.checkSelfPermission(context, Manifest.permission.SEND_SMS)
                == PackageManager.PERMISSION_GRANTED;
    }

    /**
     * Checks a typed phone number and returns it as plain digits if it is a complete U.S. number.
     * The rule itself lives in InputValidator with the app's other input rules, and this method
     * passes the call along so existing callers keep working.
     *
     * @param typed the phone number as the user typed it
     * @return the 10-digit number, or an empty string if it isn't a complete number
     */
    public static String toValidPhone(String typed) {
        return InputValidator.toValidPhone(typed);
    }

    /**
     * Checks every condition for sending a text: hardware, setting, phone number, and permission.
     *
     * @param context  any context in the app
     * @param settings the signed-in user's text settings
     * @return true only when a text can be sent right now
     */
    public static boolean canSend(Context context, SettingsRepository.SmsSettings settings) {
        return settings != null
                && settings.isReadyToSend()
                && deviceSupportsSms(context)
                && hasPermission(context);
    }

    /**
     * Sends the goal-reached text if, and only if, canSend() allows it.
     *
     * @param context    any context in the app
     * @param goalWeight the goal the user reached, in pounds, included in the message
     * @param settings   the signed-in user's text settings
     * @return true if the text was handed to Android to send, false if it was skipped or failed
     */
    public static boolean sendGoalReached(Context context, float goalWeight,
                                          SettingsRepository.SmsSettings settings) {
        if (!canSend(context, settings)) {
            return false;
        }
        String message = context.getString(R.string.sms_preview, WeightEntry.formatWeight(goalWeight));
        try {
            SmsManager smsManager = context.getSystemService(SmsManager.class);
            if (smsManager == null) {
                return false;
            }
            smsManager.sendTextMessage(settings.getPhone(), null, message, null, null);
            return true;
        } catch (SecurityException | IllegalArgumentException e) {
            // Permission was pulled at the last moment, or the number is not valid. Either way
            // the app keeps working and the user still sees the message on screen.
            return false;
        }
    }
}
