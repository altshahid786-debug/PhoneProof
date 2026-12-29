package com.phoneproof.app;

import android.content.Intent;
import android.hardware.usb.UsbManager;
import android.os.Bundle;
import android.view.View;

import androidx.activity.EdgeToEdge;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.splashscreen.SplashScreen;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.NavController;
import androidx.navigation.NavOptions;
import androidx.navigation.fragment.NavHostFragment;
import androidx.navigation.ui.AppBarConfiguration;
import androidx.navigation.ui.NavigationUI;

import com.phoneproof.app.databinding.ActivityMainBinding;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/**
 * Single-activity host managing splash screen, edge-to-edge insets, bottom navigation,
 * onboarding redirect, and USB_DEVICE_ATTACHED launch intents.
 */
public class MainActivity extends AppCompatActivity {
    private ActivityMainBinding binding;
    private NavController navController;
    private PhoneProofViewModel viewModel;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        SplashScreen.installSplashScreen(this);
        EdgeToEdge.enable(this);
        super.onCreate(savedInstanceState);

        binding = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        ViewCompat.setOnApplyWindowInsetsListener(binding.rootContainer, (view, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            binding.topAppBar.setPadding(bars.left, bars.top, bars.right, 0);
            binding.bottomNav.setPadding(bars.left, 0, bars.right, bars.bottom);
            return insets;
        });

        viewModel = new ViewModelProvider(this).get(PhoneProofViewModel.class);

        NavHostFragment navHostFragment = (NavHostFragment) getSupportFragmentManager()
                .findFragmentById(R.id.navHostFragment);
        if (navHostFragment == null) {
            return;
        }
        navController = navHostFragment.getNavController();

        setSupportActionBar(binding.topAppBar);
        Set<Integer> topLevel = new HashSet<>(Arrays.asList(
                R.id.dashboardFragment,
                R.id.usbConnectionFragment,
                R.id.inspectionHistoryFragment,
                R.id.settingsFragment
        ));
        AppBarConfiguration appBarConfig = new AppBarConfiguration.Builder(topLevel).build();
        NavigationUI.setupWithNavController(binding.topAppBar, navController, appBarConfig);
        NavigationUI.setupWithNavController(binding.bottomNav, navController);

        navController.addOnDestinationChangedListener((controller, destination, args) -> {
            int destId = destination.getId();
            boolean isOnboarding = destId == R.id.onboardingFragment;
            binding.topAppBar.setVisibility(isOnboarding ? View.GONE : View.VISIBLE);
            binding.bottomNav.setVisibility(topLevel.contains(destId) ? View.VISIBLE : View.GONE);
        });

        if (savedInstanceState == null) {
            if (!viewModel.getPrefs().isOnboardingCompleted()) {
                navController.navigate(
                        R.id.onboardingFragment,
                        null,
                        new NavOptions.Builder().setPopUpTo(R.id.dashboardFragment, true).build()
                );
            } else {
                handleUsbAttachIntent(getIntent());
            }
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (viewModel != null && viewModel.getPrefs().isOnboardingCompleted()) {
            viewModel.scanUsbDevices();
        }
    }

    @Override
    protected void onNewIntent(@NonNull Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleUsbAttachIntent(intent);
    }

    private void handleUsbAttachIntent(Intent intent) {
        if (intent == null || navController == null) {
            return;
        }
        if (UsbManager.ACTION_USB_DEVICE_ATTACHED.equals(intent.getAction())) {
            android.hardware.usb.UsbDevice attached = androidx.core.content.IntentCompat.getParcelableExtra(
                    intent, UsbManager.EXTRA_DEVICE, android.hardware.usb.UsbDevice.class);
            viewModel.onUsbAttachedIntent(attached);
            if (viewModel.getPrefs().isOnboardingCompleted()
                    && navController.getCurrentDestination() != null
                    && navController.getCurrentDestination().getId() != R.id.usbConnectionFragment) {
                navController.navigate(R.id.usbConnectionFragment);
            }
        }
    }
}
