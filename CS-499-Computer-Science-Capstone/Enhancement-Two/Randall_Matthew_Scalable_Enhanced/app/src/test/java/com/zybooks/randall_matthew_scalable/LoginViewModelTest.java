/*
 * File:        LoginViewModelTest.java
 * Project:     Scalable, a weight-tracking app (Option 3)
 * Course:      CS 499 Computer Science Capstone
 *              Southern New Hampshire University
 * Author:      Matthew Randall
 * Created:     November 12, 2026
 * Version:     1.0
 *
 * Description: Unit tests for LoginViewModel, run against a fake AuthRepository.
 */
package com.zybooks.randall_matthew_scalable;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;

import androidx.arch.core.executor.testing.InstantTaskExecutorRule;

import com.zybooks.randall_matthew_scalable.LoginViewModel.Message;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;

import java.time.Duration;

/**
 * Tests the login screen's logic: what each sign-in result turns into, the account rules, and
 * that the password array is always wiped.
 *
 * @author Matthew Randall
 * @version 1.0
 */
public class LoginViewModelTest {

    @Rule
    public InstantTaskExecutorRule instantTasks = new InstantTaskExecutorRule();

    private FakeRepositories.Auth auth;
    private LoginViewModel viewModel;

    @Before
    public void setUp() {
        auth = new FakeRepositories.Auth();
        viewModel = new LoginViewModel(auth);
    }

    private Message.Type lastMessage() {
        return viewModel.getMessage().getValue().peek().getType();
    }

    @Test
    public void successfulSignInReportsTheAccount() {
        auth.nextSignIn = AuthRepository.SignInResult.success(7L);
        viewModel.signIn("matt", "correct horse".toCharArray());

        LoginViewModel.SignedIn signedIn = viewModel.getSignedIn().getValue().getIfNotHandled();
        assertEquals(7L, signedIn.getUserId());
        assertNull("A sign-in isn't a new account", signedIn.getNewAccountName());
        assertFalse(viewModel.isBusy().getValue());
    }

    @Test
    public void wrongPasswordShowsTheMismatchMessage() {
        auth.nextSignIn = AuthRepository.SignInResult.invalid();
        viewModel.signIn("matt", "wrong".toCharArray());

        assertEquals(Message.Type.MISMATCH, lastMessage());
        assertNull(viewModel.getSignedIn().getValue());
    }

    @Test
    public void lockoutShowsMinutesRoundedUp() {
        auth.nextSignIn = AuthRepository.SignInResult.locked(Duration.ofSeconds(61));
        viewModel.signIn("matt", "wrong".toCharArray());

        Message message = viewModel.getMessage().getValue().peek();
        assertEquals(Message.Type.LOCKED, message.getType());
        assertEquals(2L, message.getLockMinutes());
    }

    @Test
    public void minutesNeverRoundDownToZero() {
        assertEquals(1L, LoginViewModel.minutesRoundedUp(5));
        assertEquals(1L, LoginViewModel.minutesRoundedUp(60));
        assertEquals(60L, LoginViewModel.minutesRoundedUp(3600));
    }

    @Test
    public void emptyUsernameIsRefusedWithoutAskingTheRepository() {
        char[] password = "correct horse".toCharArray();
        viewModel.signIn("", password);

        assertEquals(Message.Type.MISMATCH, lastMessage());
        assertEquals(0, auth.calls);
        assertArrayEquals(new char["correct horse".length()], password);
    }

    @Test
    public void newAccountRulesAreCheckedBeforeSaving() {
        viewModel.createAccount("ab", "long enough".toCharArray());
        assertEquals(Message.Type.USERNAME_SHORT, lastMessage());

        viewModel.createAccount("matt", "short".toCharArray());
        assertEquals(Message.Type.PASSWORD_SHORT, lastMessage());

        assertEquals(0, auth.calls);
    }

    @Test
    public void takenUsernameIsReported() {
        auth.nextAccountId = UserDao.NO_USER;
        viewModel.createAccount("matt", "correct horse".toCharArray());

        Message message = viewModel.getMessage().getValue().peek();
        assertEquals(Message.Type.TAKEN, message.getType());
        assertEquals("matt", message.getUsername());
    }

    @Test
    public void newAccountSignsInAndIsWelcomedByName() {
        auth.nextAccountId = 3L;
        viewModel.createAccount("matt", "correct horse".toCharArray());

        LoginViewModel.SignedIn signedIn = viewModel.getSignedIn().getValue().peek();
        assertEquals(3L, signedIn.getUserId());
        assertEquals("matt", signedIn.getNewAccountName());
    }

    @Test
    public void databaseFailureShowsAnErrorAndUnlocksTheScreen() {
        auth.failNext = true;
        viewModel.signIn("matt", "correct horse".toCharArray());

        assertEquals(Message.Type.ERROR, lastMessage());
        assertFalse(viewModel.isBusy().getValue());
    }
}
