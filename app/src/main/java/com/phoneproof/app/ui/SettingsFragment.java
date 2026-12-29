package com.phoneproof.app.ui;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.Navigation;

import com.google.android.material.snackbar.Snackbar;
import com.google.android.material.textfield.TextInputEditText;
import com.phoneproof.app.PhoneProofViewModel;
import com.phoneproof.app.R;
import com.phoneproof.app.databinding.FragmentSettingsBinding;

public class SettingsFragment extends Fragment {
    private FragmentSettingsBinding binding;
    private PhoneProofViewModel viewModel;
    private boolean initialized = false;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentSettingsBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        viewModel = new ViewModelProvider(requireActivity()).get(PhoneProofViewModel.class);

        viewModel.observeShopSettings().observe(getViewLifecycleOwner(), settings -> {
            if (settings == null || binding == null || initialized) {
                return;
            }
            initialized = true;
            binding.etShopName.setText(settings.shopName);
            binding.etShopAddress.setText(settings.shopAddress);
            binding.etShopPhone.setText(settings.shopPhone);
            binding.etDefaultTech.setText(settings.defaultTechnicianName);
            binding.etDisclaimer.setText(settings.reportDisclaimer);
            binding.swRequireConsent.setChecked(settings.requireConsentBeforeSession);
        });

        binding.btnSaveSettings.setOnClickListener(v -> {
            String shopName = textOf(binding.etShopName);
            if (shopName.isEmpty()) {
                shopName = "PhoneProof Inspection Desk";
            }
            viewModel.saveShopSettings(
                    shopName,
                    textOf(binding.etShopAddress),
                    textOf(binding.etShopPhone),
                    textOf(binding.etDefaultTech),
                    textOf(binding.etDisclaimer),
                    binding.swRequireConsent.isChecked()
            );
            Snackbar.make(v, "Settings saved locally.", Snackbar.LENGTH_SHORT).show();
        });

        binding.btnAboutFromSettings.setOnClickListener(v ->
                Navigation.findNavController(v).navigate(R.id.aboutFragment));

        binding.btnResetOnboarding.setOnClickListener(v -> {
            viewModel.getPrefs().setOnboardingCompleted(false);
            Navigation.findNavController(v).navigate(R.id.onboardingFragment);
        });
    }

    private static String textOf(TextInputEditText editText) {
        return editText.getText() == null ? "" : editText.getText().toString().trim();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
        initialized = false;
    }
}
