/*
 * File:        AppContainer.java
 * Project:     Scalable, a weight-tracking app (Option 3)
 * Course:      CS 499 Computer Science Capstone
 *              Southern New Hampshire University
 * Author:      Matthew Randall
 * Created:     November 12, 2026
 * Version:     1.0
 *
 * Description: Creates the app's repositories once and builds each screen's ViewModel with the
 *              repositories it needs.
 */
package com.zybooks.randall_matthew_scalable;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;

import java.time.Clock;

/**
 * The one place where Scalable's pieces are connected.
 *
 * The ViewModels ask for repositories in their constructors instead of creating them, which is
 * what lets the unit tests hand them fakes. Something still has to create the real ones for the
 * app, and this class does that, once, for the whole app. Screens get their ViewModels through
 * {@link #viewModelFactory()}, so no screen creates a DAO or a repository itself.
 *
 * @author Matthew Randall
 * @version 1.0
 */
public final class AppContainer {

    private static AppContainer instance;

    private final AuthRepository authRepository;
    private final WeightRepository weightRepository;
    private final GoalRepository goalRepository;
    private final SettingsRepository settingsRepository;

    /**
     * Creates the real repositories, all sharing the app's one database helper.
     *
     * @param context the application context
     */
    private AppContainer(Context context) {
        ScalableDatabase database = ScalableDatabase.getInstance(context);
        UserDao userDao = new UserDao(database);
        authRepository = new SqliteAuthRepository(userDao, Clock.systemUTC());
        weightRepository = new SqliteWeightRepository(new WeightDao(database));
        goalRepository = new SqliteGoalRepository(new GoalDao(database));
        settingsRepository = new SqliteSettingsRepository(userDao);
    }

    /**
     * @param context any context in the app
     * @return the app's single container
     */
    public static synchronized AppContainer get(Context context) {
        if (instance == null) {
            instance = new AppContainer(context.getApplicationContext());
        }
        return instance;
    }

    /**
     * @return a factory that builds any of Scalable's ViewModels with the real repositories
     */
    public ViewModelProvider.Factory viewModelFactory() {
        return new ViewModelProvider.Factory() {
            @NonNull
            @Override
            @SuppressWarnings("unchecked")
            public <T extends ViewModel> T create(@NonNull Class<T> modelClass) {
                if (modelClass == LoginViewModel.class) {
                    return (T) new LoginViewModel(authRepository);
                } else if (modelClass == WeightLogViewModel.class) {
                    return (T) new WeightLogViewModel(weightRepository, goalRepository,
                            settingsRepository);
                } else if (modelClass == GoalViewModel.class) {
                    return (T) new GoalViewModel();
                } else if (modelClass == SmsSettingsViewModel.class) {
                    return (T) new SmsSettingsViewModel(settingsRepository);
                }
                throw new IllegalArgumentException("Unknown ViewModel " + modelClass.getName());
            }
        };
    }
}
