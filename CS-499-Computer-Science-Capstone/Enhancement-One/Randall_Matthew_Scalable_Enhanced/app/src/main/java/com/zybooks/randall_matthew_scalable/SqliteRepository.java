/*
 * File:        SqliteRepository.java
 * Project:     Scalable, a weight-tracking app (Option 3)
 * Course:      CS 499 Computer Science Capstone
 *              Southern New Hampshire University
 * Author:      Matthew Randall
 * Created:     November 12, 2026
 * Version:     1.0
 *
 * Description: The shared base for Scalable's SQLite repositories. It runs every database call
 *              on one background thread and reports the result through a RepositoryCallback.
 */
package com.zybooks.randall_matthew_scalable;

import java.util.concurrent.Callable;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Base class for the repositories that read and write Scalable's SQLite database.
 *
 * In the original app, most screens called the DAOs directly on the main thread, and only the
 * login screen used a background thread. Every database call now goes through {@link #run},
 * which hands the work to a background executor, so nothing touches the database on the main
 * thread and the screens no longer need to know how data is stored.
 *
 * All repositories share one single-thread executor by default. SQLite allows only one writer at
 * a time, so running every call on one thread, in the order the calls were made, means writes
 * never wait on each other, and a read that follows a write always sees that write. The
 * executor can also be passed in, which the instrumented tests use to run work in place.
 *
 * @author Matthew Randall
 * @version 1.0
 */
abstract class SqliteRepository {

    /** The one background thread that all of the app's database work runs on. */
    private static final ExecutorService DATABASE_THREAD =
            Executors.newSingleThreadExecutor(runnable -> {
                Thread thread = new Thread(runnable, "scalable-database");
                // A database thread should never keep the app's process alive on its own.
                thread.setDaemon(true);
                return thread;
            });

    private final Executor executor;

    /** Creates a repository that uses the shared database thread. */
    SqliteRepository() {
        this(DATABASE_THREAD);
    }

    /**
     * Creates a repository that runs its work on the given executor.
     *
     * @param executor where database work runs
     */
    SqliteRepository(Executor executor) {
        this.executor = executor;
    }

    /**
     * Runs one piece of database work in the background and reports how it went.
     *
     * Any exception from the work is caught and sent to the callback's onError. Without this, an
     * exception would end the task silently, and the screen would wait forever for an answer.
     *
     * @param work     the database work, which returns the result
     * @param callback receives the result or the error, or null if the caller doesn't need either
     * @param <T>      the type of the result
     */
    protected <T> void run(Callable<T> work, RepositoryCallback<T> callback) {
        executor.execute(() -> {
            T result;
            try {
                result = work.call();
            } catch (Exception e) {
                if (callback != null) {
                    callback.onError(e);
                }
                return;
            }
            // Kept outside the try block, so an exception thrown by the callback itself isn't
            // mistaken for a database error and reported a second time through onError.
            if (callback != null) {
                callback.onSuccess(result);
            }
        });
    }
}
