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
import com.phoneproof.core.adb.model.AdbDiagnosticSnapshot;
import com.phoneproof.core.adb.parser.BatteryHealthReport;
import com.phoneproof.core.model.TestStatus;
import com.phoneproof.core.usb.UsbDeviceReport;

import java.util.Locale;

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

        renderEmptyAdbState();
        viewModel.observeAdbSnapshot().observe(getViewLifecycleOwner(), snap -> {
            if (snap == null) {
                renderEmptyAdbState();
                return;
            }
            renderBatteryHealth(snap.getBatteryHealth());
            renderSystemInfo(snap);
        });
    }

    private void renderEmptyAdbState() {
        StatusStyleHelper.applyTestStatus(binding.tvBatteryHealthPill, TestStatus.UNAVAILABLE);
        binding.tvBatteryHealthHeadline.setText("Battery Health: UNAVAILABLE");
        binding.tvBatteryHealthDetails.setText(
                "OS Health   : UNAVAILABLE (requires authorized ADB)\n"
                        + "Est. Cap %  : UNAVAILABLE\n"
                        + "Level       : UNAVAILABLE\n"
                        + "Status      : UNAVAILABLE\n"
                        + "Voltage     : UNAVAILABLE\n"
                        + "Temperature : UNAVAILABLE\n"
                        + "Cycle Count : UNAVAILABLE\n"
                        + "Charge Cntr : UNAVAILABLE"
        );
        binding.tvBatteryHealthLimitations.setText(
                "Connect an Android target with USB debugging enabled and approve the RSA prompt on the USB Link screen to inspect battery health. For iPhone targets, OS battery telemetry is UNAVAILABLE without undocumented Apple protocols."
        );

        binding.tvOverviewSystem.setText(
                "Manufacturer   : UNAVAILABLE\n"
                        + "Model          : UNAVAILABLE\n"
                        + "Codename       : UNAVAILABLE\n"
                        + "Android / SDK  : UNAVAILABLE\n"
                        + "Build / Patch  : UNAVAILABLE\n"
                        + "CPU ABI        : UNAVAILABLE\n"
                        + "RAM            : UNAVAILABLE\n"
                        + "Storage (/data): UNAVAILABLE\n"
                        + "Display        : UNAVAILABLE\n"
                        + "Sensors        : UNAVAILABLE\n"
                        + "Wi-Fi / BT     : UNAVAILABLE\n"
                        + "IMEI / Serial  : RESTRICTED (optional, never DB key)"
        );
    }

    private void renderBatteryHealth(@Nullable BatteryHealthReport bat) {
        if (bat == null) {
            return;
        }
        StatusStyleHelper.applyTestStatus(binding.tvBatteryHealthPill, bat.getHealthEvaluation());
        String headline = bat.getOsHealthLabel();
        if (bat.getEstimatedCapacityPercent() != null) {
            headline += "  •  Est. " + bat.getEstimatedCapacityPercent() + "%";
        }
        binding.tvBatteryHealthHeadline.setText("Health: " + headline);

        String capText = bat.getEstimatedCapacityPercent() != null
                ? bat.getEstimatedCapacityPercent() + "% (OS full/design ratio)"
                : "UNAVAILABLE (not exposed by OS)";
        String levelText = bat.getLevelPercent() != null ? bat.getLevelPercent() + "%" : "UNAVAILABLE";
        String voltText = bat.getVoltageMillivolts() != null
                ? String.format(Locale.ROOT, "%d mV (%.2f V)", bat.getVoltageMillivolts(), bat.getVoltageMillivolts() / 1000.0)
                : "UNAVAILABLE";
        String tempText = bat.getTemperatureCelsius() != null
                ? String.format(Locale.ROOT, "%.1f °C", bat.getTemperatureCelsius())
                : "UNAVAILABLE";
        String cycleText = bat.getCycleCount() != null ? String.valueOf(bat.getCycleCount()) : "UNAVAILABLE";
        String counterText = bat.getChargeCounterMicroAh() != null
                ? String.format(Locale.ROOT, "%d mAh (%d µAh)", bat.getChargeCounterMicroAh() / 1000L, bat.getChargeCounterMicroAh())
                : "UNAVAILABLE";
        String techText = bat.getTechnology().isEmpty() ? "UNAVAILABLE" : bat.getTechnology();

        binding.tvBatteryHealthDetails.setText(
                "OS Health   : " + bat.getOsHealthLabel() + "\n"
                        + "Est. Cap %  : " + capText + "\n"
                        + "Level       : " + levelText + "\n"
                        + "Charging    : " + bat.getChargingStatusLabel() + "\n"
                        + "Power Src   : " + bat.getPowerSource() + "\n"
                        + "Voltage     : " + voltText + "\n"
                        + "Temperature : " + tempText + "\n"
                        + "Technology  : " + techText + "\n"
                        + "Cycle Count : " + cycleText + "\n"
                        + "Charge Cntr : " + counterText + "\n"
                        + "Captured At : " + StatusStyleHelper.formatTimestamp(bat.getCollectedAtMs())
        );

        String note = bat.getLimitations();
        if (!bat.getCapacitySourceNote().isEmpty()) {
            note = bat.getCapacitySourceNote() + "\n" + note;
        }
        binding.tvBatteryHealthLimitations.setText(note);
    }

    private void renderSystemInfo(AdbDiagnosticSnapshot snap) {
        String sensorLine = snap.getSensorSummary() != null
                ? snap.getSensorSummary().getSummaryText()
                : "UNAVAILABLE";
        String radioLine = snap.getRadioStatus() != null
                ? snap.getRadioStatus().toSummary()
                : "UNAVAILABLE";

        binding.tvOverviewSystem.setText(
                "Manufacturer   : " + orUnavail(snap.getManufacturer()) + "\n"
                        + "Model          : " + orUnavail(snap.getModel()) + "\n"
                        + "Codename       : " + orUnavail(snap.getCodename()) + "\n"
                        + "Android        : " + orUnavail(snap.getAndroidVersion()) + "\n"
                        + "SDK Level      : " + orUnavail(snap.getSdkLevel()) + "\n"
                        + "Build ID       : " + orUnavail(snap.getBuildDisplay()) + "\n"
                        + "Security Patch : " + orUnavail(snap.getSecurityPatch()) + "\n"
                        + "CPU ABI        : " + orUnavail(snap.getCpuAbi()) + "\n"
                        + "RAM            : " + orUnavail(snap.getRamSummary()) + "\n"
                        + "Storage (/data): " + orUnavail(snap.getStorageSummary()) + "\n"
                        + "Display Size   : " + orUnavail(snap.getDisplaySize()) + "\n"
                        + "Display Density: " + orUnavail(snap.getDisplayDensity()) + "\n"
                        + "Sensors        : " + sensorLine + "\n"
                        + "Wi-Fi / BT     : " + radioLine + "\n"
                        + "IMEI / Serial  : RESTRICTED (optional, never DB key)\n"
                        + "Method         : AUTOMATED_ADB (read-only allowlist)\n"
                        + "Captured At    : " + StatusStyleHelper.formatTimestamp(snap.getCollectedAtMs())
        );
    }

    private static String orUnavail(String value) {
        return (value == null || value.trim().isEmpty()) ? "UNAVAILABLE" : value.trim();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
