/*
 * File:        DemoDataProvider.java (debug builds only)
 * Project:     Scalable, a weight-tracking app (Option 3)
 * Course:      CS 499 Computer Science Capstone
 *              Southern New Hampshire University
 * Author:      Matthew Randall
 * Created:     November 19, 2026
 * Version:     1.0
 *
 * Description: Starts DemoAccountLoader when a debug build launches.
 */
package com.zybooks.randall_matthew_scalable;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * Runs the demo account loader once each time a debug build starts.
 *
 * Android creates every content provider listed in the manifest when the app process starts,
 * so onCreate is a dependable place to kick off the loader without changing any main-code
 * class. The work itself runs on its own background thread, because onCreate runs on the main
 * thread and hashing a password and inserting thousands of rows would freeze the launch.
 *
 * This provider only lives in the debug source set and serves no data; the query, insert,
 * update, and delete methods do nothing.
 *
 * @author Matthew Randall
 * @version 1.0
 */
public class DemoDataProvider extends ContentProvider {

    @Override
    public boolean onCreate() {
        Context context = getContext();
        if (context != null) {
            Context app = context.getApplicationContext();
            new Thread(() -> DemoAccountLoader.loadIfMissing(app), "demo-account-loader").start();
        }
        return true;
    }

    @Nullable
    @Override
    public Cursor query(@NonNull Uri uri, @Nullable String[] projection, @Nullable String selection,
                        @Nullable String[] selectionArgs, @Nullable String sortOrder) {
        return null;
    }

    @Nullable
    @Override
    public String getType(@NonNull Uri uri) {
        return null;
    }

    @Nullable
    @Override
    public Uri insert(@NonNull Uri uri, @Nullable ContentValues values) {
        return null;
    }

    @Override
    public int delete(@NonNull Uri uri, @Nullable String selection,
                      @Nullable String[] selectionArgs) {
        return 0;
    }

    @Override
    public int update(@NonNull Uri uri, @Nullable ContentValues values,
                      @Nullable String selection, @Nullable String[] selectionArgs) {
        return 0;
    }
}
