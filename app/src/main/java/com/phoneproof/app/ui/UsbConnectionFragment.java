package com.phoneproof.app.ui;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.NavController;
import androidx.navigation.Navigation;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.google.android.material.snackbar.Snackbar;
import com.phoneproof.app.PhoneProofViewModel;
import com.phoneproof.app.R;
import com.phoneproof.app.databinding.FragmentUsbConnectionBinding;
import com.phoneproof.app.ui.adapter.UsbDeviceAdapter;
import com.phoneproof.core.adb.model.AdbDiagnosticSnapshot;
import com.phoneproof.core.usb.UsbConnectionSnapshot;
import com.phoneproof.core.usb.UsbDescriptorSnapshot;
import com.phoneproof.core.usb.UsbDeviceReport;
import com.phoneproof.core.usb.UsbInterfaceSnapshot;

public class UsbConnectionFragment extends Fragment {
    private FragmentUsbConnectionBinding binding;
    private PhoneProofViewModel viewModel;
    private UsbDeviceAdapter adapter;
    @Nullable
    private UsbDeviceReport currentActive;
    @Nullable
    private AdbDiagnosticSnapshot latestAdbSnapshot;
    private boolean interfaceClaimed = false;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentUsbConnectionBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        viewModel = new ViewModelProvider(requireActivity()).get(PhoneProofViewModel.class);
        NavController nav = Navigation.findNavController(view);

        Bundle args = getArguments();
        boolean triggerAutoSweep = false;
        if (args != null) {
            if (args.containsKey("inspectionId")) {
                viewModel.setActiveInspectionId(args.getString("inspectionId"));
            }
            if (args.getBoolean("autoSweep", false)) {
                triggerAutoSweep = true;
                args.putBoolean("autoSweep", false);
            }
        }

        adapter = new UsbDeviceAdapter(device -> {
            currentActive = device;
            renderActiveDevice(device, interfaceClaimed, "");
            if (!device.getDescriptor().hasPermission()) {
                viewModel.requestUsbPermission(device.getDescriptor().getDeviceName());
            }
        });
        binding.rvUsbDevices.setLayoutManager(new LinearLayoutManager(requireContext()));
        binding.rvUsbDevices.setAdapter(adapter);

        binding.btnRunFullSweep.setOnClickListener(v -> viewModel.startFullDiagnosticSweep());
        binding.btnOpenQrWebTest.setOnClickListener(v -> nav.navigate(R.id.qrWebTestFragment));
        binding.btnScanUsb.setOnClickListener(v -> viewModel.scanUsbDevices());
        binding.btnOpenDevSettings.setOnClickListener(v -> openDeveloperOrUsbSettings());
        binding.btnCopySweepLog.setOnClickListener(v -> copyCurrentDiagnosticLog(v));
        binding.btnOpenAdbGuide.setOnClickListener(v -> nav.navigate(R.id.adbGuidanceFragment));
        binding.btnManualMode.setOnClickListener(v -> nav.navigate(R.id.diagnosticCentreFragment));
        binding.btnViewOverviewFromUsb.setOnClickListener(v -> nav.navigate(R.id.deviceOverviewFragment));
        binding.btnReleaseUsb.setOnClickListener(v -> viewModel.releaseUsb());

        binding.btnRequestPermission.setOnClickListener(v -> {
            if (currentActive != null) {
                viewModel.requestUsbPermission(currentActive.getDescriptor().getDeviceName());
            }
        });

        binding.btnReadMtp.setOnClickListener(v -> {
            if (currentActive != null) {
                viewModel.readMtpInfo(currentActive.getDescriptor().getDeviceName());
            }
        });

        binding.btnVerifyClaim.setOnClickListener(v -> {
            if (currentActive != null) {
                viewModel.verifyAdbInterfaceClaim(currentActive.getDescriptor().getDeviceName());
            }
        });

        binding.btnConnectAdb.setOnClickListener(v -> viewModel.connectAdbAndCollectTelemetry());

        binding.btnSaveAdbToSession.setOnClickListener(v -> {
            if (latestAdbSnapshot == null) {
                return;
            }
            boolean saved = viewModel.saveAdbSnapshotToActiveSession(latestAdbSnapshot);
            if (!saved) {
                Snackbar.make(v, "Create an inspection session first to save ADB telemetry.",
                        Snackbar.LENGTH_LONG).setAction("New", a -> nav.navigate(R.id.newInspectionFragment)).show();
            } else {
                Snackbar.make(v, "Saved device & battery health results to active session.",
                        Snackbar.LENGTH_SHORT).show();
            }
        });

        binding.btnLinkSession.setOnClickListener(v -> {
            if (currentActive == null) {
                return;
            }
            String activeSessionId = viewModel.getActiveInspectionIdValue();
            if (activeSessionId == null || activeSessionId.isEmpty()) {
                Snackbar.make(v, "Create an inspection session first to save this USB snapshot.",
                        Snackbar.LENGTH_LONG).setAction("New", a -> nav.navigate(R.id.newInspectionFragment)).show();
                return;
            }
            viewModel.linkUsbDeviceToActiveInspection(currentActive,
                    currentActive.getClassification().getSummary());
            Snackbar.make(v, "Saved USB descriptor snapshot to session " + shortId(activeSessionId),
                    Snackbar.LENGTH_SHORT).show();
        });

        viewModel.observeUsbSnapshot().observe(getViewLifecycleOwner(), this::renderSnapshot);

        viewModel.observeMtpResult().observe(getViewLifecycleOwner(), mtp -> {
            if (mtp == null || binding == null) {
                return;
            }
            binding.tvMtpSummary.setVisibility(View.VISIBLE);
            binding.tvMtpSummary.setText("MTP (No Dev Mode): " + mtp.toCompactSummary());
        });

        viewModel.observeFullSweepReport().observe(getViewLifecycleOwner(), report -> {
            if (report == null || binding == null) {
                return;
            }
            binding.btnRunFullSweep.setEnabled(!report.isRunning());
            binding.btnRunFullSweep.setText(report.isRunning()
                    ? "Running Full Sweep..."
                    : getString(R.string.action_run_full_sweep));
            binding.tvSweepCounts.setText("P:" + report.getPassCount()
                    + " W:" + report.getWarningCount()
                    + " F:" + report.getErrorCount());
            binding.tvSweepHeadline.setText(report.getHeadline());
            binding.tvSweepLog.setText(report.getFormattedReport());
        });

        viewModel.observeAdbStatus().observe(getViewLifecycleOwner(), adbStatus -> {
            if (adbStatus == null || binding == null) {
                return;
            }
            StatusStyleHelper.applyAdbState(binding.tvAdbStatePill, adbStatus.getState());
            binding.tvAdbStatusMessage.setText(adbStatus.getMessage());
            if (!adbStatus.getKeyFingerprint().isEmpty()) {
                binding.tvAdbFingerprint.setVisibility(View.VISIBLE);
                binding.tvAdbFingerprint.setText("Controller RSA SHA-256: " + adbStatus.getKeyFingerprint());
            } else {
                binding.tvAdbFingerprint.setVisibility(View.GONE);
            }
        });

        viewModel.observeAdbSnapshot().observe(getViewLifecycleOwner(), snap -> {
            latestAdbSnapshot = snap;
            if (binding == null) {
                return;
            }
            if (snap != null && snap.getBatteryHealth() != null) {
                binding.tvAdbBatterySummary.setVisibility(View.VISIBLE);
                binding.tvAdbBatterySummary.setText(snap.getBatteryHealth().toCompactSummary());
                binding.btnSaveAdbToSession.setEnabled(true);
            } else {
                binding.tvAdbBatterySummary.setVisibility(View.GONE);
                binding.btnSaveAdbToSession.setEnabled(false);
            }
        });

        if (triggerAutoSweep) {
            viewModel.startFullDiagnosticSweep();
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        if (viewModel != null) {
            viewModel.scanUsbDevices();
        }
    }

    private void openDeveloperOrUsbSettings() {
        try {
            startActivity(new android.content.Intent(
                    android.provider.Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS));
        } catch (RuntimeException ex) {
            try {
                startActivity(new android.content.Intent(android.provider.Settings.ACTION_SETTINGS));
            } catch (RuntimeException ignored) {
                if (getView() != null) {
                    Snackbar.make(getView(), "Could not open Android Settings on this device.",
                            Snackbar.LENGTH_SHORT).show();
                }
            }
        }
    }

    private void copyCurrentDiagnosticLog(View anchor) {
        String text = binding != null ? binding.tvSweepLog.getText().toString() : "";
        if (text.trim().isEmpty()) {
            text = "No diagnostic output yet.";
        }
        android.content.ClipboardManager cm = (android.content.ClipboardManager)
                requireContext().getSystemService(android.content.Context.CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(android.content.ClipData.newPlainText("PhoneProof Diagnostic Log", text));
            Snackbar.make(anchor, "Diagnostic & error log copied to clipboard.", Snackbar.LENGTH_SHORT).show();
        }
    }

    private void renderSnapshot(@Nullable UsbConnectionSnapshot snapshot) {
        if (snapshot == null || binding == null) {
            return;
        }
        StatusStyleHelper.applyUsbState(binding.tvUsbStatePill, snapshot.getState());
        binding.tvUsbStatusMessage.setText(snapshot.getStatusMessage());
        String hostText = snapshot.getHostSupportDetail();
        if (!snapshot.getRawProbeSummary().isEmpty()) {
            hostText += "\nRaw probe: " + snapshot.getRawProbeSummary();
        }
        binding.tvHostCapability.setText(hostText);

        // If no sweep report has been shown yet, still display the live raw USB probe log
        if (viewModel.observeFullSweepReport().getValue() == null
                && !snapshot.getDiagnosticLog().isEmpty()) {
            StringBuilder sb = new StringBuilder();
            for (String line : snapshot.getDiagnosticLog()) {
                if (sb.length() > 0) {
                    sb.append('\n');
                }
                sb.append(line);
            }
            binding.tvSweepLog.setText(sb.toString());
        }

        boolean hasDevices = !snapshot.getDetectedDevices().isEmpty();
        adapter.submitList(snapshot.getDetectedDevices());
        binding.rvUsbDevices.setVisibility(hasDevices ? View.VISIBLE : View.GONE);
        binding.tvUsbListEmpty.setVisibility(hasDevices ? View.GONE : View.VISIBLE);

        interfaceClaimed = snapshot.isInterfaceClaimVerified();
        binding.btnConnectAdb.setEnabled(interfaceClaimed);

        currentActive = snapshot.getActiveDevice();
        if (currentActive != null) {
            renderActiveDevice(currentActive, interfaceClaimed, snapshot.getClaimDetail());
        } else {
            binding.cardSelectedDevice.setVisibility(View.GONE);
        }
    }

    private void renderActiveDevice(UsbDeviceReport report, boolean claimed, String claimDetail) {
        binding.cardSelectedDevice.setVisibility(View.VISIBLE);
        UsbDescriptorSnapshot desc = report.getDescriptor();

        binding.tvActiveTitle.setText(report.getDisplayTitle());
        String details = "Vendor Hint : " + report.getClassification().getVendorHint() + " (hint only)\n"
                + "VID : PID   : " + report.getFormattedVidPid() + "\n"
                + "Device Path : " + desc.getDeviceName() + "\n"
                + "Device Class: 0x" + String.format("%02X", desc.getDeviceClass())
                + " / 0x" + String.format("%02X", desc.getDeviceSubclass())
                + " / 0x" + String.format("%02X", desc.getDeviceProtocol()) + "\n"
                + "Permission  : " + (desc.hasPermission() ? "GRANTED" : "NOT GRANTED") + "\n"
                + "Serial Read : " + (desc.isSerialAccessRestricted() ? "RESTRICTED (OS policy)" : "Accessible") + "\n"
                + "ADB Ready   : " + (report.getClassification().isAdbReady() ? "YES (bulk IN+OUT found)" : "NO");
        binding.tvActiveDetails.setText(details);

        StringBuilder ifaceSb = new StringBuilder();
        for (UsbInterfaceSnapshot iface : desc.getInterfaces()) {
            if (ifaceSb.length() > 0) {
                ifaceSb.append("\n");
            }
            ifaceSb.append("IF #").append(iface.getId())
                    .append(" cls=0x").append(String.format("%02X", iface.getInterfaceClass()))
                    .append(" sub=0x").append(String.format("%02X", iface.getInterfaceSubclass()))
                    .append(" proto=0x").append(String.format("%02X", iface.getInterfaceProtocol()))
                    .append(" eps=").append(iface.getEndpoints().size());
            if (iface.isAdbSignature()) {
                ifaceSb.append(" [ADB]");
            }
            if (!iface.getName().isEmpty()) {
                ifaceSb.append(" (").append(iface.getName()).append(")");
            }
        }
        binding.tvActiveInterfaces.setText(ifaceSb.length() == 0
                ? "Interfaces: none reported."
                : ifaceSb.toString());

        binding.tvNextStep.setText(report.getClassification().getLimitationOrNextStep());

        binding.btnRequestPermission.setEnabled(!desc.hasPermission());
        binding.btnReadMtp.setEnabled(desc.hasPermission() && !claimed);
        binding.btnVerifyClaim.setEnabled(desc.hasPermission() && report.getClassification().isAdbReady() && !claimed);
        binding.btnReleaseUsb.setEnabled(claimed);

        if (claimed && !claimDetail.isEmpty()) {
            binding.tvClaimResult.setVisibility(View.VISIBLE);
            binding.tvClaimResult.setText(claimDetail);
        } else {
            binding.tvClaimResult.setVisibility(View.GONE);
        }
    }

    private static String shortId(String id) {
        return id.length() >= 8 ? id.substring(0, 8) : id;
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
