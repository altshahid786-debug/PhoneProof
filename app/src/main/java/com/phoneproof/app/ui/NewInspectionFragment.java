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

import com.phoneproof.app.PhoneProofViewModel;
import com.phoneproof.app.R;
import com.phoneproof.app.databinding.FragmentNewInspectionBinding;

public class NewInspectionFragment extends Fragment {
    private FragmentNewInspectionBinding binding;
    private PhoneProofViewModel viewModel;
    private boolean requireConsent = true;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentNewInspectionBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        viewModel = new ViewModelProvider(requireActivity()).get(PhoneProofViewModel.class);

        viewModel.observeShopSettings().observe(getViewLifecycleOwner(), settings -> {
            if (settings == null) {
                return;
            }
            requireConsent = settings.requireConsentBeforeSession;
            if (textOf(binding.etTechnicianName).isEmpty()) {
                binding.etTechnicianName.setText(settings.defaultTechnicianName);
            }
        });

        binding.btnCreateSession.setOnClickListener(v -> {
            String label = textOf(binding.etDeviceLabel);
            if (label.isEmpty()) {
                binding.tilDeviceLabel.setError("Enter a device label to identify this session.");
                return;
            }
            binding.tilDeviceLabel.setError(null);

            boolean consent = binding.cbConsent.isChecked();
            if (requireConsent && !consent) {
                binding.tvConsentError.setVisibility(View.VISIBLE);
                return;
            }
            binding.tvConsentError.setVisibility(View.GONE);
            binding.btnCreateSession.setEnabled(false);

            viewModel.createInspection(
                    label,
                    textOf(binding.etCustomerName),
                    textOf(binding.etCustomerPhone),
                    textOf(binding.etTechnicianName),
                    consent,
                    textOf(binding.etNotes),
                    inspectionId -> requireActivity().runOnUiThread(() -> {
                        if (!isAdded() || binding == null) {
                            return;
                        }
                        Bundle args = new Bundle();
                        args.putString("inspectionId", inspectionId);
                        Navigation.findNavController(requireView())
                                .navigate(R.id.usbConnectionFragment, args);
                    })
            );
        });
    }

    private static String textOf(com.google.android.material.textfield.TextInputEditText editText) {
        return editText.getText() == null ? "" : editText.getText().toString().trim();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
