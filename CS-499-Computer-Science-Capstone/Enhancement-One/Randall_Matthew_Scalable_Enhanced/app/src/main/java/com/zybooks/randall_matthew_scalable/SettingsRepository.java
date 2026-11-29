/*
 * File:        SettingsRepository.java
 * Project:     Scalable, a weight-tracking app (Option 3)
 * Course:      CS 499 Computer Science Capstone
 *              Southern New Hampshire University
 * Author:      Matthew Randall
 * Created:     November 12, 2026
 * Version:     1.0
 *
 * Description: What the screens can ask of a user's text notification settings.
 *              SqliteSettingsRepository is the version backed by the real database.
 */
package com.zybooks.randall_matthew_scalable;

/**
 * Text notification settings for the signed-in user.
 *
 * In the original app, SmsNotifier read and wrote these through UserDao on the main thread,
 * once for every keystroke in the phone field. They now go through this repository like the
 * rest of the app's data.
 *
 * @author Matthew Randall
 * @version 1.0
 */
public interface SettingsRepository {

    /** One user's text notification settings. Objects of this class never change. */
    final class SmsSettings {

        /** Settings for a user who hasn't turned texts on. */
        public static final SmsSettings OFF = new SmsSettings(false, "");

        private final boolean enabled;
        private final String phone;

        /**
         * @param enabled true if the user turned goal texts on
         * @param phone   the 10-digit number for goal texts, or an empty string
         */
        public SmsSettings(boolean enabled, String phone) {
            this.enabled = enabled;
            this.phone = phone == null ? "" : phone;
        }

        /** @return true if the user turned goal texts on */
        public boolean isEnabled() {
            return enabled;
        }

        /** @return the 10-digit number for goal texts, or an empty string */
        public String getPhone() {
            return phone;
        }

        /** @return true if a goal text has both permission from the user and a number to go to */
        public boolean isReadyToSend() {
            return enabled && !phone.isEmpty();
        }
    }

    /**
     * Loads a user's text notification settings.
     *
     * @param userId   the signed-in user
     * @param callback receives the settings
     */
    void loadSmsSettings(long userId, RepositoryCallback<SmsSettings> callback);

    /**
     * Turns goal texts on or off for a user.
     *
     * @param userId   the signed-in user
     * @param enabled  true to turn texts on
     * @param callback receives true once it is saved, or null if the caller doesn't need to know
     */
    void setSmsEnabled(long userId, boolean enabled, RepositoryCallback<Boolean> callback);

    /**
     * Saves the number goal texts go to. Anything that isn't a complete 10-digit number is saved
     * as an empty string, so a partial number can never be texted.
     *
     * @param userId   the signed-in user
     * @param typed    the phone number as typed
     * @param callback receives true once it is saved, or null if the caller doesn't need to know
     */
    void setSmsPhone(long userId, String typed, RepositoryCallback<Boolean> callback);
}
