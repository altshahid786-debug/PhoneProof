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

import com.phoneproof.app.PhoneProofViewModel;
import com.phoneproof.app.R;
import com.phoneproof.app.databinding.FragmentDashboardBinding;
import com.phoneproof.app.ui.adapter.InspectionAdapter;

public class DashboardFragment extends Fragment {
    private FragmentDashboardBinding binding;
    private PhoneProofViewModel viewModel;
    private InspectionAdapter recentAdapter;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentDashboardBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        viewModel = new ViewModelProvider(requireActivity()).get(PhoneProofViewModel.class);
        NavController nav = Navigation.findNavController(view);

        recentAdapter = new InspectionAdapter(inspection -> {
            viewModel.setActiveInspectionId(inspection.id);
            Bundle args = new Bundle();
            args.putString("inspectionId", inspection.id);
            nav.navigate(R.id.inspectionDetailFragment, args);
        });
        binding.rvRecentInspections.setLayoutManager(new LinearLayoutManager(requireContext()));
        binding.rvRecentInspections.setAdapter(recentAdapter);

        binding.cardUsbBanner.setOnClickListener(v -> nav.navigate(R.id.usbConnectionFragment));
        binding.btnRunFullSweepDash.setOnClickListener(v -> {
            Bundle args = new Bundle();
            args.putBoolean("autoSweep", true);
            nav.navigate(R.id.usbConnectionFragment, args);
        });
        binding.btnQrWebTestDash.setOnClickListener(v -> nav.navigate(R.id.qrWebTestFragment));
        binding.btnAntiFraudDash.setOnClickListener(v -> nav.navigate(R.id.shopAntiFraudFragment));
        binding.btnPcSyncDash.setOnClickListener(v -> nav.navigate(R.id.pcSyncFragment));
        binding.btnNewInspection.setOnClickListener(v -> nav.navigate(R.id.newInspectionFragment));
        binding.btnConnectDevice.setOnClickListener(v -> nav.navigate(R.id.usbConnectionFragment));
        binding.btnDeviceOverview.setOnClickListener(v -> nav.navigate(R.id.deviceOverviewFragment));
        binding.btnDiagnosticCentre.setOnClickListener(v -> nav.navigate(R.id.diagnosticCentreFragment));
        binding.btnAdbGuidance.setOnClickListener(v -> nav.navigate(R.id.adbGuidanceFragment));
        binding.btnAbout.setOnClickListener(v -> nav.navigate(R.id.aboutFragment));

        viewModel.observeUsbSnapshot().observe(getViewLifecycleOwner(), snapshot -> {
            if (snapshot == null) {
                return;
            }
            StatusStyleHelper.applyUsbState(binding.tvDashUsbPill, snapshot.getState());
            binding.tvDashUsbMessage.setText(snapshot.getStatusMessage());
        });

        viewModel.observeTotalInspections().observe(getViewLifecycleOwner(),
                count -> binding.tvStatTotal.setText(String.valueOf(count == null ? 0 : count)));
        viewModel.observeActiveInspections().observe(getViewLifecycleOwner(),
                count -> binding.tvStatActive.setText(String.valueOf(count == null ? 0 : count)));
        viewModel.observeCompletedInspections().observe(getViewLifecycleOwner(),
                count -> binding.tvStatCompleted.setText(String.valueOf(count == null ? 0 : count)));
        viewModel.observeTotalFailedTests().observe(getViewLifecycleOwner(),
                count -> binding.tvStatFailed.setText(String.valueOf(count == null ? 0 : count)));

        viewModel.observeRecentInspections().observe(getViewLifecycleOwner(), list -> {
            recentAdapter.submitList(list);
            boolean empty = list == null || list.isEmpty();
            binding.tvRecentEmpty.setVisibility(empty ? View.VISIBLE : View.GONE);
            binding.rvRecentInspections.setVisibility(empty ? View.GONE : View.VISIBLE);
        });

        viewModel.observeRecentReports().observe(getViewLifecycleOwner(), reports -> {
            if (reports == null || reports.isEmpty()) {
                binding.tvReportsSummary.setText(getString(R.string.reports_empty));
                return;
            }
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < reports.size(); i++) {
                com.phoneproof.core.database.entity.ReportEntity r = reports.get(i);
                if (i > 0) {
                    sb.append("\n");
                }
                sb.append("• ").append(r.verificationId)
                        .append(r.signedLocally ? " [Signed]" : " [Hashed]")
                        .append(" — ").append(StatusStyleHelper.formatTimestamp(r.createdAtMs));
            }
            binding.tvReportsSummary.setText(sb.toString());
        });
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
