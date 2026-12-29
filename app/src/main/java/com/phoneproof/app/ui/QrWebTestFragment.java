package com.phoneproof.app.ui;

import android.graphics.Bitmap;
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
import com.phoneproof.app.PhoneProofViewModel;
import com.phoneproof.app.R;
import com.phoneproof.app.databinding.FragmentQrWebTestBinding;
import com.phoneproof.app.web.LocalWebDiagnosticServer;
import com.phoneproof.core.model.TestMethod;
import com.phoneproof.core.model.TestStatus;
import com.phoneproof.core.reporting.QrCodeRenderer;

import java.util.Map;

/**
 * Zero-Developer-Mode, zero-install QR Browser Self-Test screen.
 * Serves an offline HTML5 test suite over local Wi-Fi/Hotspot so UPI & privacy apps stay untouched.
 */
public class QrWebTestFragment extends Fragment {
    private FragmentQrWebTestBinding binding;
    private PhoneProofViewModel viewModel;
    private LocalWebDiagnosticServer server;
    @Nullable
    private LocalWebDiagnosticServer.WebSubmission latestSubmission;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentQrWebTestBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        viewModel = new ViewModelProvider(requireActivity()).get(PhoneProofViewModel.class);

        server = new LocalWebDiagnosticServer(new LocalWebDiagnosticServer.Listener() {
            @Override
            public void onSubmissionReceived(@NonNull LocalWebDiagnosticServer.WebSubmission submission) {
                if (!isAdded()) {
                    return;
                }
                requireActivity().runOnUiThread(() -> renderSubmission(submission));
            }

            @Override
            public void onServerError(@NonNull String message) {
                if (!isAdded()) {
                    return;
                }
                requireActivity().runOnUiThread(() -> {
                    if (binding != null) {
                        binding.tvQrStatus.setText("Error: " + message);
                    }
                });
            }
        });

        binding.btnToggleQrServer.setOnClickListener(v -> {
            if (server.isRunning()) {
                stopServer();
            } else {
                startServer();
            }
        });

        binding.btnSaveQrResults.setOnClickListener(v -> saveSubmission(v));
    }

    private void startServer() {
        String url = server.start();
        if (url == null || binding == null) {
            return;
        }
        binding.tvQrStatus.setText("Listening locally (offline) — scan QR with target phone camera:");
        binding.tvQrUrl.setText(url);
        binding.tvQrUrl.setVisibility(View.VISIBLE);
        binding.btnToggleQrServer.setText("Stop Offline QR Test");
        Bitmap qr = QrCodeRenderer.renderBitmapOrNull(url, 480);
        if (qr != null) {
            binding.ivQrCode.setImageBitmap(qr);
            binding.ivQrCode.setVisibility(View.VISIBLE);
        } else {
            binding.ivQrCode.setVisibility(View.GONE);
            binding.tvQrStatus.setText("Server running (QR encode error — type URL below manually):");
        }
    }

    private void stopServer() {
        if (server != null) {
            server.stop();
        }
        if (binding != null) {
            binding.tvQrStatus.setText("Server stopped");
            binding.ivQrCode.setVisibility(View.GONE);
            binding.tvQrUrl.setVisibility(View.GONE);
            binding.btnToggleQrServer.setText("Start Offline QR Test");
        }
    }

    private void renderSubmission(LocalWebDiagnosticServer.WebSubmission submission) {
        latestSubmission = submission;
        if (binding == null) {
            return;
        }
        binding.cardQrResults.setVisibility(View.VISIBLE);
        binding.tvQrStatus.setText(submission.isAgentMode()
                ? "Native PhoneProof Agent results received (no Developer Mode)!"
                : "Results received from target browser!");

        StringBuilder sb = new StringBuilder();
        if (!submission.getDeviceLabel().isEmpty()) {
            sb.append("Device Label: ").append(submission.getDeviceLabel()).append('\n');
        }
        if (!submission.getSummaryText().isEmpty()) {
            sb.append(submission.getSummaryText()).append("\n\n");
        }
        sb.append("Recorded Checks (").append(submission.getTestStatuses().size()).append("):\n");
        for (Map.Entry<String, String> entry : submission.getTestStatuses().entrySet()) {
            String act = submission.getActualValues().get(entry.getKey());
            sb.append("• ").append(entry.getKey()).append(" = ").append(entry.getValue());
            if (act != null && !act.isEmpty()) {
                sb.append(" (").append(act).append(')');
            }
            sb.append('\n');
        }
        if (!submission.getNotes().isEmpty()) {
            sb.append("\nNotes: ").append(submission.getNotes());
        }
        binding.tvQrSummary.setText(sb.toString().trim());
    }

    private void saveSubmission(View anchor) {
        if (latestSubmission == null) {
            return;
        }
        String activeId = viewModel.getActiveInspectionIdValue();
        if (activeId == null || activeId.isEmpty()) {
            Snackbar.make(anchor, "Create an inspection session first to save results.",
                    Snackbar.LENGTH_LONG)
                    .setAction("New", v -> Navigation.findNavController(anchor).navigate(R.id.newInspectionFragment))
                    .show();
            return;
        }
        int saved = 0;
        String defaultNote = latestSubmission.isAgentMode()
                ? "Collected via PhoneProof Agent APK (zero Developer Mode)."
                : "Collected via target browser QR self-test (zero Developer Mode).";
        String combinedNotes = latestSubmission.getNotes().isEmpty()
                ? defaultNote
                : latestSubmission.getNotes() + " | " + defaultNote;

        for (Map.Entry<String, String> entry : latestSubmission.getTestStatuses().entrySet()) {
            TestStatus status;
            try {
                status = TestStatus.valueOf(entry.getValue());
            } catch (IllegalArgumentException ignored) {
                continue;
            }
            String actual = latestSubmission.getActualValues().get(entry.getKey());
            if (actual == null || actual.isEmpty()) {
                actual = "tch_zones".equals(entry.getKey())
                        ? "Touch coverage " + latestSubmission.getTouchCoveragePct()
                                + "% (max " + latestSubmission.getMaxTouchPointsSeen() + " fingers)"
                        : (latestSubmission.isAgentMode() ? "PhoneProof Agent native check" : "Target browser self-test");
            }
            viewModel.recordTestResult(
                    activeId,
                    entry.getKey(),
                    status,
                    TestMethod.GUIDED_MANUAL,
                    actual,
                    combinedNotes
            );
            saved++;
        }
        Snackbar.make(anchor, "Saved " + saved + " result(s) to session.",
                Snackbar.LENGTH_SHORT).show();
    }

    @Override
    public void onDestroyView() {
        stopServer();
        super.onDestroyView();
        binding = null;
    }
}
