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
import com.phoneproof.app.databinding.FragmentDeviceOverviewBinding;
import com.phoneproof.core.usb.UsbDeviceReport;

public class DeviceOverviewFragment extends Fragment {
    private FragmentDeviceOverviewBinding binding;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentDeviceOverviewBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        PhoneProofViewModel viewModel = new ViewModelProvider(requireActivity())
                .get(PhoneProofViewModel.class);

        binding.btnGoUsb.setOnClickListener(v ->
                Navigation.findNavController(v).navigate(R.id.usbConnectionFragment));

        viewModel.observeUsbSnapshot().observe(getViewLifecycleOwner(), snapshot -> {
            if (snapshot == null || snapshot.getActiveDevice() == null) {
                binding.tvOverviewUsb.setText("Status      : NOT CONNECTED\n"
                        + "Method      : USB Descriptor\n"
                        + "Detail      : Attach a target device over a data-capable USB cable to populate descriptor fields.");
                return;
            }
            UsbDeviceReport dev = snapshot.getActiveDevice();
            binding.tvOverviewUsb.setText("Title       : " + dev.getDisplayTitle() + "\n"
                    + "VID : PID   : " + dev.getFormattedVidPid() + "\n"
                    + "Vendor Hint : " + dev.getClassification().getVendorHint() + " (not verified identity)\n"
                    + "ADB IF      : " + (dev.getClassification().isAdbReady() ? "Detected (bulk IN+OUT)" : "Not exposed") + "\n"
                    + "Permission  : " + (dev.getDescriptor().hasPermission() ? "Granted" : "Required") + "\n"
                    + "Captured At : " + StatusStyleHelper.formatTimestamp(snapshot.getUpdatedAtMs()));
        });
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
