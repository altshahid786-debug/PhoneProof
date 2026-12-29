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

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;
import com.phoneproof.app.PhoneProofViewModel;
import com.phoneproof.app.R;
import com.phoneproof.app.databinding.FragmentInspectionDetailBinding;
import com.phoneproof.app.ui.adapter.AuditEventAdapter;
import com.phoneproof.core.database.entity.TestResultEntity;
import com.phoneproof.core.model.InspectionStatus;

public class InspectionDetailFragment extends Fragment {
    private FragmentInspectionDetailBinding binding;
    private PhoneProofViewModel viewModel;
    private AuditEventAdapter auditAdapter;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentInspectionDetailBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        viewModel = new ViewModelProvider(requireActivity()).get(PhoneProofViewModel.class);
        NavController nav = Navigation.findNavController(view);

        Bundle args = getArguments();
        String inspectionId = args != null ? args.getString("inspectionId") : viewModel.getActiveInspectionIdValue();
        if (inspectionId == null || inspectionId.isEmpty()) {
            nav.navigateUp();
            return;
        }
        viewModel.setActiveInspectionId(inspectionId);

        auditAdapter = new AuditEventAdapter();
        binding.rvAudit.setLayoutManager(new LinearLayoutManager(requireContext()));
        binding.rvAudit.setAdapter(auditAdapter);

        binding.btnOpenDiagnostics.setOnClickListener(v -> {
            Bundle b = new Bundle();
            b.putString("inspectionId", inspectionId);
            nav.navigate(R.id.diagnosticCentreFragment, b);
        });

        binding.btnLinkUsbFromDetail.setOnClickListener(v -> {
            Bundle b = new Bundle();
            b.putString("inspectionId", inspectionId);
            nav.navigate(R.id.usbConnectionFragment, b);
        });

        binding.btnAntiFraudFromDetail.setOnClickListener(v -> {
            Bundle b = new Bundle();
            b.putString("inspectionId", inspectionId);
            nav.navigate(R.id.shopAntiFraudFragment, b);
        });

        binding.btnPcSyncFromDetail.setOnClickListener(v -> {
            Bundle b = new Bundle();
            b.putString("inspectionId", inspectionId);
            nav.navigate(R.id.pcSyncFragment, b);
        });

        binding.btnMarkComplete.setOnClickListener(v -> {
            viewModel.updateInspectionStatus(inspectionId, InspectionStatus.COMPLETED,
                    "Session marked completed by technician.");
            Snackbar.make(v, "Inspection session marked Completed.", Snackbar.LENGTH_SHORT).show();
        });

        binding.btnGeneratePdf.setOnClickListener(v -> {
            binding.btnGeneratePdf.setEnabled(false);
            viewModel.generatePdfReport(
                    inspectionId,
                    report -> requireActivity().runOnUiThread(() -> {
                        if (!isAdded() || binding == null) {
                            return;
                        }
                        binding.btnGeneratePdf.setEnabled(true);
                        new MaterialAlertDialogBuilder(requireContext())
                                .setTitle("Signed PDF Report Generated")
                                .setMessage("Verify ID: " + report.getEntity().verificationId
                                        + "\nFile: " + report.getPdfFile().getAbsolutePath()
                                        + "\nFile SHA-256: " + report.getEntity().sha256Hash
                                        + "\nKeystore Signed: " + (report.getEntity().signedLocally ? "YES (ECDSA P-256)" : "NO")
                                        + "\nSigner FP: " + report.getSignatureFingerprint()
                                        + "\nQR Payload: " + report.getVerificationPayload())
                                .setPositiveButton("OK", null)
                                .show();
                    }),
                    error -> requireActivity().runOnUiThread(() -> {
                        if (!isAdded() || binding == null) {
                            return;
                        }
                        binding.btnGeneratePdf.setEnabled(true);
                        Snackbar.make(requireView(), "PDF failed: " + error, Snackbar.LENGTH_LONG).show();
                    })
            );
        });

        binding.btnResumeSession.setOnClickListener(v -> {
            viewModel.updateInspectionStatus(inspectionId, InspectionStatus.IN_PROGRESS,
                    "Session resumed by technician.");
            Snackbar.make(v, "Session resumed.", Snackbar.LENGTH_SHORT).show();
        });

        binding.btnDeleteSession.setOnClickListener(v ->
                new MaterialAlertDialogBuilder(requireContext())
                        .setTitle("Delete Inspection Session?")
                        .setMessage("This permanently removes the session, linked test results, and report records from local storage.")
                        .setNegativeButton("Cancel", null)
                        .setPositiveButton("Delete", (d, w) ->
                                viewModel.deleteInspection(inspectionId, ignored ->
                                        requireActivity().runOnUiThread(() -> {
                                            if (isAdded()) {
                                                nav.navigateUp();
                                            }
                                        })))
                        .show());

        binding.btnExportJsonV1.setOnClickListener(v -> {
            binding.btnExportJsonV1.setEnabled(false);
            viewModel.exportInspectionBundleV1(
                    inspectionId,
                    result -> requireActivity().runOnUiThread(() -> {
                        if (!isAdded() || binding == null) {
                            return;
                        }
                        binding.btnExportJsonV1.setEnabled(true);
                        new MaterialAlertDialogBuilder(requireContext())
                                .setTitle("v1.0.0 JSON Bundle Exported")
                                .setMessage("File: " + result.getFile().getAbsolutePath()
                                        + "\nTests: " + result.getResultCount()
                                        + "\nSHA-256: " + result.getSha256Hex()
                                        + "\n\nPreview:\n" + result.getJsonPreview())
                                .setPositiveButton("OK", null)
                                .show();
                    }),
                    error -> requireActivity().runOnUiThread(() -> {
                        if (!isAdded() || binding == null) {
                            return;
                        }
                        binding.btnExportJsonV1.setEnabled(true);
                        Snackbar.make(requireView(), "Export failed: " + error, Snackbar.LENGTH_LONG).show();
                    })
            );
        });

        viewModel.observeInspection(inspectionId).observe(getViewLifecycleOwner(), entity -> {
            if (entity == null || binding == null) {
                return;
            }
            binding.tvDetailTitle.setText(entity.deviceLabel);
            StatusStyleHelper.applyInspectionStatus(binding.tvDetailStatus, entity.status);
            String meta = "UUID    : " + entity.id + "\n"
                    + "Created : " + StatusStyleHelper.formatTimestamp(entity.createdAtMs) + "\n"
                    + "Updated : " + StatusStyleHelper.formatTimestamp(entity.updatedAtMs) + "\n"
                    + "Consent : " + (entity.consentGranted ? "Granted" : "Not recorded") + "\n"
                    + "USB     : " + entity.connectionSummary;
            if (!entity.notes.isEmpty()) {
                meta += "\nNotes   : " + entity.notes;
            }
            binding.tvDetailMeta.setText(meta);
            binding.btnMarkComplete.setEnabled(entity.status != InspectionStatus.COMPLETED);
        });

        viewModel.observeResultsForInspection(inspectionId).observe(getViewLifecycleOwner(), results -> {
            if (results == null || binding == null) {
                return;
            }
            int pass = 0, warn = 0, fail = 0, unavail = 0, notTested = 0;
            for (TestResultEntity r : results) {
                switch (r.status) {
                    case PASS:
                        pass++;
                        break;
                    case WARNING:
                        warn++;
                        break;
                    case FAIL:
                        fail++;
                        break;
                    case UNAVAILABLE:
                        unavail++;
                        break;
                    default:
                        notTested++;
                        break;
                }
            }
            binding.tvDetailCounts.setText(
                    "Pass " + pass + "  •  Warn " + warn + "  •  Fail " + fail
                            + "  •  Unavail " + unavail + "  •  Pending " + notTested
            );
        });

        viewModel.observeAuditForInspection(inspectionId).observe(getViewLifecycleOwner(), auditAdapter::submitList);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
