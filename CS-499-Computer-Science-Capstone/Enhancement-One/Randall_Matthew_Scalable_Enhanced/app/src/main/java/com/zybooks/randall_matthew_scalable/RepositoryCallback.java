/*
 * File:        RepositoryCallback.java
 * Project:     Scalable, a weight-tracking app (Option 3)
 * Course:      CS 499 Computer Science Capstone
 *              Southern New Hampshire University
 * Author:      Matthew Randall
 * Created:     November 12, 2026
 * Version:     1.0
 *
 * Description: How a repository hands back the result of work it did on the background thread.
 */
package com.zybooks.randall_matthew_scalable;

import android.util.Log;

/**
 * Receives the result of a repository call once the background work is finished.
 *
 * Repository methods return right away and do their database work on a background thread, so
 * the answer can't be a return value. It arrives here instead, on that background thread. The
 * ViewModels pass it along to the screen with LiveData.postValue, which is safe to call from any
 * thread, so a callback never touches a view directly.
 *
 * A failure, such as a full disk or a damaged database, goes to onError rather than coming back
 * as an empty result. That way an error can't be mistaken for "no weigh-ins yet."
 *
 * @param <T> the type of the result
 * @author Matthew Randall
 * @version 1.0
 */
public interface RepositoryCallback<T> {

    /** Tag for Logcat messages from repository callbacks. */
    String TAG = "Repository";

    /**
     * Called with the result when the work succeeds.
     *
     * @param result the result, which may be null where a method says so
     */
    void onSuccess(T result);

    /**
     * Called instead of onSuccess when the work fails. By default the error is only logged, so
     * callers that need to tell the user override this.
     *
     * @param error what went wrong
     */
    default void onError(Exception error) {
        Log.e(TAG, "Repository call failed", error);
    }
}
