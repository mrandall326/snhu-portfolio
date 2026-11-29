/*
 * File:        Event.java
 * Project:     Scalable, a weight-tracking app (Option 3)
 * Course:      CS 499 Computer Science Capstone
 *              Southern New Hampshire University
 * Author:      Matthew Randall
 * Created:     November 12, 2026
 * Version:     1.0
 *
 * Description: Wraps a one-time message from a ViewModel, such as "show this snackbar," so it
 *              is acted on once and not again when the screen is rebuilt.
 */
package com.zybooks.randall_matthew_scalable;

/**
 * A one-time message sent from a ViewModel to its screen through LiveData.
 *
 * LiveData always hands its latest value to a screen that starts observing it, which is what
 * keeps a screen's state through a rotation. That is right for state like the list of weigh-ins,
 * but wrong for one-time things like a snackbar or opening the next screen, which would happen
 * again after every rotation. Wrapping those in an Event lets the screen take the content once,
 * after which it reads as already handled.
 *
 * @param <T> the type of the message
 * @author Matthew Randall
 * @version 1.0
 */
public final class Event<T> {

    private final T content;
    private boolean handled;

    /** @param content the message */
    public Event(T content) {
        this.content = content;
    }

    /**
     * @return the message the first time this is called, and null every time after that
     */
    public T getIfNotHandled() {
        if (handled) {
            return null;
        }
        handled = true;
        return content;
    }

    /** @return the message whether or not it was handled, for tests */
    public T peek() {
        return content;
    }
}
