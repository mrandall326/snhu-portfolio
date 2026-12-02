/*
 * File:        SmsSettingsViewModel.java
 * Project:     Scalable, a weight-tracking app (Option 3)
 * Course:      CS 499 Computer Science Capstone
 *              Southern New Hampshire University
 * Author:      Matthew Randall
 * Created:     November 12, 2026
 * Version:     1.0
 *
 * Description: Holds the signed-in user's text notification settings for the text notification
 *              screen, and saves changes through SettingsRepository.
 */
package com.zybooks.randall_matthew_scalable;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

/**
 * The ViewModel behind SmsNotificationFragment.
 *
 * The fragment still handles Android's permission prompt, since that has to come from a screen,
 * but the user's own choices, whether texts are on and which number they go to, now live here.
 * {@link #getSettings()} is null until the first load finishes, and after that it always holds
 * the current settings. Changes show on screen right away and are saved in the background.
 *
 * In the original app, every keystroke in the phone field wrote to the database on the main
 * thread. Now a number is only saved when the complete number actually changes.
 *
 * @author Matthew Randall
 * @version 1.0
 */
public class SmsSettingsViewModel extends ViewModel {

    private final SettingsRepository settingsRepository;
    private final MutableLiveData<SettingsRepository.SmsSettings> settings = new MutableLiveData<>();

    private long userId = UserDao.NO_USER;

    /** @param settingsRepository where the settings are stored */
    public SmsSettingsViewModel(SettingsRepository settingsRepository) {
        this.settingsRepository = settingsRepository;
    }

    /** @return the current settings, or null until they have loaded */
    public LiveData<SettingsRepository.SmsSettings> getSettings() {
        return settings;
    }

    /**
     * Loads the signed-in user's settings the first time the screen opens.
     *
     * @param userId the signed-in user
     */
    public void start(long userId) {
        if (this.userId == userId) {
            return;
        }
        this.userId = userId;
        settingsRepository.loadSmsSettings(userId,
                new RepositoryCallback<SettingsRepository.SmsSettings>() {
                    @Override
                    public void onSuccess(SettingsRepository.SmsSettings loaded) {
                        settings.postValue(loaded);
                    }

                    @Override
                    public void onError(Exception error) {
                        RepositoryCallback.super.onError(error);
                        // Treat unreadable settings as off, which is the safe choice.
                        settings.postValue(SettingsRepository.SmsSettings.OFF);
                    }
                });
    }

    /** @return true once the settings have loaded */
    public boolean isLoaded() {
        return settings.getValue() != null;
    }

    /** @return true if texts are turned on */
    public boolean isEnabled() {
        SettingsRepository.SmsSettings current = settings.getValue();
        return current != null && current.isEnabled();
    }

    /** @return the saved 10-digit number, or an empty string */
    public String getPhone() {
        SettingsRepository.SmsSettings current = settings.getValue();
        return current != null ? current.getPhone() : "";
    }

    /**
     * Turns texts on or off.
     *
     * @param enabled true to turn texts on
     */
    public void setEnabled(boolean enabled) {
        if (!isLoaded() || isEnabled() == enabled) {
            return;
        }
        settings.setValue(new SettingsRepository.SmsSettings(enabled, getPhone()));
        settingsRepository.setSmsEnabled(userId, enabled, null);
    }

    /**
     * Saves a typed phone number, but only when the complete number changes. A partial number
     * is stored as an empty string, so it can never be texted.
     *
     * @param typed the phone field's text
     */
    public void setPhone(String typed) {
        if (!isLoaded()) {
            return;
        }
        String phone = InputValidator.toValidPhone(typed);
        if (phone.equals(getPhone())) {
            return;
        }
        settings.setValue(new SettingsRepository.SmsSettings(isEnabled(), phone));
        settingsRepository.setSmsPhone(userId, phone, null);
    }
}
