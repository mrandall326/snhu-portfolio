/*
 * File:        LoginFragment.java
 * Project:     Scalable, a weight-tracking app (Option 3)
 * Course:      CS 360 Mobile Architecture and Programming
 *              Southern New Hampshire University
 * Author:      Matthew Randall
 * Created:     October 1, 2026
 * Updated:     November 12, 2026 (CS 499 Computer Science Capstone)
 * Version:     3.0
 *
 * Description: Login screen, which also creates new accounts. Passes what the user typed to
 *              LoginViewModel, shows its answers, and moves on to the weigh-in grid once the
 *              user is signed in.
 */
package com.zybooks.randall_matthew_scalable;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.fragment.NavHostFragment;

import com.zybooks.randall_matthew_scalable.databinding.FragmentLoginBinding;

/**
 * Login screen, which also handles creating a new account.
 *
 * This screen only reads the fields, enables the buttons, and shows results. The work happens in
 * LoginViewModel: it checks the input with InputValidator and sends it to AuthRepository, which
 * hashes the password on the background thread and applies login throttling. Any problem comes
 * back as a message under the password field, and a success comes back as the account to sign
 * in, at which point this screen records the session and opens the weigh-in grid.
 *
 * The password is read out of the field as a char array rather than a String and handed to the
 * ViewModel, which makes sure it is wiped once the check is done. A String can't be cleared and
 * may stay in memory until the garbage collector gets to it, while an array can be overwritten
 * right away.
 *
 * @author Matthew Randall
 * @version 3.0
 */
public class LoginFragment extends Fragment {

    private FragmentLoginBinding binding;
    private LoginViewModel viewModel;

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, ViewGroup container,
                             Bundle savedInstanceState) {
        binding = FragmentLoginBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        viewModel = new ViewModelProvider(this,
                AppContainer.get(requireContext()).viewModelFactory()).get(LoginViewModel.class);

        // Re-check the buttons every time either field changes, so they turn on the moment both
        // fields have something in them and turn back off if either is cleared.
        TextWatcher watcher = new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) { }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) { }

            @Override
            public void afterTextChanged(Editable s) {
                updateButtons();
                // Any message showing was about what was typed before.
                binding.loginMessage.setVisibility(View.GONE);
            }
        };
        binding.usernameInput.addTextChangedListener(watcher);
        binding.passwordInput.addTextChangedListener(watcher);

        // Pressing Done on the keyboard from the password field signs in, so a returning user
        // can go from typing to their history without lifting a thumb to the button.
        binding.passwordInput.setOnEditorActionListener((v, actionId, event) -> {
            boolean donePressed = actionId == EditorInfo.IME_ACTION_DONE
                    || (event != null && event.getKeyCode() == KeyEvent.KEYCODE_ENTER);
            if (donePressed && binding.signInButton.isEnabled()) {
                viewModel.signIn(getUsername(), getPassword());
                return true;
            }
            return false;
        });

        binding.signInButton.setOnClickListener(v -> viewModel.signIn(getUsername(), getPassword()));
        binding.createAccountButton.setOnClickListener(v ->
                viewModel.createAccount(getUsername(), getPassword()));

        // While a check runs, the fields and buttons are locked so a second attempt can't start.
        viewModel.isBusy().observe(getViewLifecycleOwner(), busy -> {
            boolean isBusy = Boolean.TRUE.equals(busy);
            binding.usernameInput.setEnabled(!isBusy);
            binding.passwordInput.setEnabled(!isBusy);
            updateButtons();
        });

        viewModel.getMessage().observe(getViewLifecycleOwner(), event -> {
            LoginViewModel.Message message = event.getIfNotHandled();
            if (message != null) {
                showMessage(message);
            }
        });

        viewModel.getSignedIn().observe(getViewLifecycleOwner(), event -> {
            LoginViewModel.SignedIn signedIn = event.getIfNotHandled();
            if (signedIn != null) {
                finishSignIn(signedIn);
            }
        });

        updateButtons();
    }

    /**
     * Enables both buttons only when the username and password are both filled in and no check
     * is running.
     */
    private void updateButtons() {
        boolean busy = Boolean.TRUE.equals(viewModel.isBusy().getValue());
        boolean ready = !busy && !getUsername().isEmpty() && getPasswordLength() > 0;
        binding.signInButton.setEnabled(ready);
        binding.createAccountButton.setEnabled(ready);
    }

    /** Turns a message from the ViewModel into words under the password field. */
    private void showMessage(LoginViewModel.Message message) {
        String text;
        switch (message.getType()) {
            case LOCKED:
                int minutes = (int) message.getLockMinutes();
                text = getResources().getQuantityString(R.plurals.login_error_locked, minutes, minutes);
                binding.passwordInput.setText(null);
                break;
            case USERNAME_SHORT:
                text = getString(R.string.login_error_username_short,
                        InputValidator.MIN_USERNAME_LENGTH);
                break;
            case USERNAME_LONG:
                text = getString(R.string.login_error_username_long,
                        InputValidator.MAX_USERNAME_LENGTH);
                break;
            case PASSWORD_SHORT:
                text = getString(R.string.login_error_password_short,
                        InputValidator.MIN_PASSWORD_LENGTH);
                break;
            case PASSWORD_LONG:
                text = getString(R.string.login_error_password_long,
                        InputValidator.MAX_PASSWORD_LENGTH);
                break;
            case TAKEN:
                // Both fields stay filled in, so a returning user who tapped the wrong button
                // can just tap Sign in.
                text = getString(R.string.login_error_taken, message.getUsername());
                break;
            case ERROR:
                text = getString(R.string.login_error_generic);
                break;
            case MISMATCH:
            default:
                // The same message is used whether the username doesn't exist or the password
                // is wrong, so the screen never confirms which usernames have accounts.
                text = getString(R.string.login_error_mismatch);
                binding.passwordInput.setText(null);
                break;
        }
        binding.loginMessage.setText(text);
        binding.loginMessage.setVisibility(View.VISIBLE);
    }

    /** Records the session and opens the weigh-in grid. */
    private void finishSignIn(LoginViewModel.SignedIn signedIn) {
        if (signedIn.getNewAccountName() != null) {
            Toast.makeText(requireContext(),
                    getString(R.string.login_message_account_created, signedIn.getNewAccountName()),
                    Toast.LENGTH_SHORT).show();
        }
        SessionManager.signIn(requireContext(), signedIn.getUserId());
        NavHostFragment.findNavController(this).navigate(R.id.action_login_to_weightLog);
    }

    /** @return the typed username with spaces trimmed from both ends */
    private String getUsername() {
        Editable text = binding.usernameInput.getText();
        return text == null ? "" : text.toString().trim();
    }

    /** Copies the typed password into a new char array, which the ViewModel wipes when done. */
    private char[] getPassword() {
        Editable text = binding.passwordInput.getText();
        if (text == null) {
            return new char[0];
        }
        char[] password = new char[text.length()];
        text.getChars(0, text.length(), password, 0);
        return password;
    }

    /** @return how many characters are in the password field, without copying the password */
    private int getPasswordLength() {
        Editable text = binding.passwordInput.getText();
        return text == null ? 0 : text.length();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
