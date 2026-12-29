package com.phoneproof.app.ui;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.res.ColorStateList;
import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.Navigation;

import com.google.android.material.snackbar.Snackbar;
import com.phoneproof.app.PhoneProofViewModel;
import com.phoneproof.app.R;
import com.phoneproof.app.databinding.FragmentShopAntiFraudBinding;
import com.phoneproof.core.model.AntiTamperEvaluator;
import com.phoneproof.core.model.BatteryStressAnalyzer;
import com.phoneproof.core.model.IphonePanicAnalyzer;
import com.phoneproof.core.model.TestMethod;
import com.phoneproof.core.model.TestStatus;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/**
 * Offline Used-Phone Shop Anti-Fraud & Pre-Purchase Intake Workbench.
 *
 * Combines:
 * 1) Display IC-swap & physical anti-tamper checklist + Apple Parts & Service History selector.
 * 2) Battery age vs cycle-count mismatch checker + Agent 3-min stress test risk selector.
 * 3) Zero-permission offline iPhone panic-full / ResetCounter (.ips) log analyzer via SAF picker.
 * 4) Honest composite risk evaluation saved incrementally to Room without auto-passing unperformed checks.
 */
public class ShopAntiFraudFragment extends Fragment {
    private static final int MAX_LOG_BYTES = 262_144;

    private FragmentShopAntiFraudBinding binding;
    private PhoneProofViewModel viewModel;
    private String activeInspectionId;

    @Nullable
    private BatteryStressAnalyzer.CycleMismatchResult lastCycleResult;
    @Nullable
    private IphonePanicAnalyzer.AnalysisReport lastPanicReport;
    @Nullable
    private AntiTamperEvaluator.IntakeInput lastInput;
    @Nullable
    private AntiTamperEvaluator.Assessment lastAssessment;

    private final ActivityResultLauncher<String[]> openLogLauncher =
            registerForActivityResult(new ActivityResultContracts.OpenDocument(), uri -> {
                if (uri != null) {
                    readAndAnalyzeUri(uri);
                }
            });

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentShopAntiFraudBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        viewModel = new ViewModelProvider(requireActivity()).get(PhoneProofViewModel.class);

        Bundle args = getArguments();
        activeInspectionId = (args != null && args.getString("inspectionId") != null)
                ? args.getString("inspectionId")
                : viewModel.getActiveInspectionIdValue();

        binding.btnOpenBlackCheck.setOnClickListener(v ->
                Navigation.findNavController(v).navigate(R.id.displayReferenceFragment));

        binding.btnCheckCycles.setOnClickListener(v -> evaluateCycles());
        binding.btnPickPanicFile.setOnClickListener(v -> openLogLauncher.launch(new String[]{"*/*"}));
        binding.btnAnalyzePanic.setOnClickListener(v -> analyzePanicFromField());
        binding.btnEvaluateRisk.setOnClickListener(v -> evaluateOverallRisk());
        binding.btnCopyRisk.setOnClickListener(this::copyRiskSummary);
        binding.btnSaveRiskToSession.setOnClickListener(this::saveRiskToSession);
    }

    private void evaluateCycles() {
        int age = parsePositiveInt(binding.etBatAgeMonths, -1);
        int health = parsePositiveInt(binding.etBatHealthPct, -1);
        int cycles = parsePositiveInt(binding.etBatCycles, -1);

        lastCycleResult = BatteryStressAnalyzer.evaluateAgeVsCycles(age, health, cycles);
        binding.tvCycleMismatchResult.setText(
                lastCycleResult.getRiskLevel().getLabel() + ": " + lastCycleResult.getExplanation());
        binding.tvCycleMismatchResult.setTextColor(colorForRisk(lastCycleResult.getRiskLevel()));
    }

    private void readAndAnalyzeUri(@NonNull Uri uri) {
        try (InputStream is = requireContext().getContentResolver().openInputStream(uri)) {
            if (is == null) {
                binding.tvPanicResult.setText("Could not open selected file.");
                return;
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int remaining = MAX_LOG_BYTES;
            while (remaining > 0) {
                int n = is.read(buf, 0, Math.min(buf.length, remaining));
                if (n < 0) {
                    break;
                }
                out.write(buf, 0, n);
                remaining -= n;
            }
            String text = new String(out.toByteArray(), StandardCharsets.UTF_8);
            binding.etPanicLog.setText(text);
            runPanicAnalysis(text, remaining == 0);
        } catch (IOException | SecurityException ex) {
            binding.tvPanicResult.setText("Failed to read file: " + ex.getMessage());
            binding.tvPanicResult.setTextColor(ContextCompat.getColor(requireContext(), R.color.pp_status_fail));
        }
    }

    private void analyzePanicFromField() {
        String text = binding.etPanicLog.getText() == null ? "" : binding.etPanicLog.getText().toString();
        runPanicAnalysis(text, false);
    }

    private void runPanicAnalysis(@NonNull String text, boolean truncated) {
        lastPanicReport = IphonePanicAnalyzer.analyze(text);
        String out = lastPanicReport.formatText();
        if (truncated) {
            out = "[Note: File exceeded 256 KB — analyzed first 256 KB offline.]\n" + out;
        }
        binding.tvPanicResult.setText(out);
        binding.tvPanicResult.setTextColor(ContextCompat.getColor(
                requireContext(),
                lastPanicReport.isPanicDetected() ? R.color.pp_status_fail : R.color.pp_status_pass
        ));
    }

    private void evaluateOverallRisk() {
        // Auto-evaluate cycle fields if user filled them in without tapping Check first.
        if (hasAnyText(binding.etBatAgeMonths) || hasAnyText(binding.etBatHealthPct) || hasAnyText(binding.etBatCycles)) {
            evaluateCycles();
        }
        // Always sync panic log analysis with the current text field to avoid stale results.
        if (hasAnyText(binding.etPanicLog)) {
            analyzePanicFromField();
        } else {
            lastPanicReport = null;
            binding.tvPanicResult.setText("No log analyzed yet.");
            binding.tvPanicResult.setTextColor(ContextCompat.getColor(requireContext(), R.color.pp_text_secondary));
        }

        AntiTamperEvaluator.IntakeInput in = new AntiTamperEvaluator.IntakeInput();
        in.oledShowsGreyGlow = binding.cbOledGreyGlow.isChecked();
        in.thickChinOrBadCorners = binding.cbThickChin.isChecked();
        in.poorTiltOrDimBrightness = binding.cbPoorTilt.isChecked();
        in.trueToneOrAutoBrightMissing = binding.cbTrueToneMissing.isChecked();
        in.activationOrCarrierLocked = binding.cbActivationLock.isChecked();
        in.screwMarksOrGlueLift = binding.cbScrewMarks.isChecked();
        in.liquidIndicatorTriggered = binding.cbLciTriggered.isChecked();
        in.dustUnderCameraLens = binding.cbDustCamera.isChecked();
        in.applePartsHistory = selectedApplePartsHistory();
        in.panicLogAlert = lastPanicReport != null && lastPanicReport.isPanicDetected();
        in.batteryStressRisk = selectedStressRisk();
        in.cycleMismatchRisk = lastCycleResult != null
                ? lastCycleResult.getRiskLevel()
                : BatteryStressAnalyzer.RiskLevel.INCONCLUSIVE;

        lastInput = in;
        lastAssessment = AntiTamperEvaluator.evaluate(in);

        binding.cardRiskResult.setVisibility(View.VISIBLE);
        applyOverallRiskPill(binding.tvRiskBadge, lastAssessment.getRisk());
        binding.tvRiskDetails.setText(lastAssessment.formatSummary());
    }

    private void copyRiskSummary(View anchor) {
        if (lastAssessment == null) {
            evaluateOverallRisk();
        }
        String text = buildCombinedSummary();
        ClipboardManager cm = (ClipboardManager) requireContext().getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText("PhoneProof Anti-Fraud Summary", text));
            Snackbar.make(anchor, "Risk summary copied to clipboard.", Snackbar.LENGTH_SHORT).show();
        }
    }

    private void saveRiskToSession(View anchor) {
        if (lastAssessment == null || lastInput == null) {
            evaluateOverallRisk();
        }
        String sessionId = (activeInspectionId != null && !activeInspectionId.isEmpty())
                ? activeInspectionId
                : viewModel.getActiveInspectionIdValue();
        if (sessionId == null || sessionId.isEmpty()) {
            Snackbar.make(anchor, "Create an inspection session first to save results.",
                            Snackbar.LENGTH_LONG)
                    .setAction("New", v -> Navigation.findNavController(anchor).navigate(R.id.newInspectionFragment))
                    .show();
            return;
        }

        int updatedTests = 0;
        String disclaimer = "Anti-fraud intake check (cannot guarantee absence of skilled IC/BMS swap).";

        if (lastInput.oledShowsGreyGlow) {
            viewModel.recordTestResult(sessionId, "dsp_uniformity", TestStatus.FAIL,
                    TestMethod.GUIDED_MANUAL, "Grey/blue glow on #000000 (possible LCD copy on OLED)", disclaimer);
            updatedTests++;
        } else if (lastInput.poorTiltOrDimBrightness) {
            viewModel.recordTestResult(sessionId, "dsp_uniformity", TestStatus.WARNING,
                    TestMethod.GUIDED_MANUAL, "Off-angle color shift or weak max brightness", disclaimer);
            updatedTests++;
        }

        if (lastInput.trueToneOrAutoBrightMissing) {
            viewModel.recordTestResult(sessionId, "dsp_brightness", TestStatus.WARNING,
                    TestMethod.GUIDED_MANUAL, "True Tone / auto-brightness missing or erratic", disclaimer);
            updatedTests++;
        }

        if (lastInput.thickChinOrBadCorners || lastInput.screwMarksOrGlueLift) {
            String obs = (lastInput.thickChinOrBadCorners ? "Thick chin/bad corners. " : "")
                    + (lastInput.screwMarksOrGlueLift ? "Screw marks/glue lift/frame gap." : "");
            viewModel.recordTestResult(sessionId, "phy_glass_frame", TestStatus.WARNING,
                    TestMethod.GUIDED_MANUAL, obs.trim(), disclaimer);
            updatedTests++;
        }

        if (lastInput.dustUnderCameraLens) {
            viewModel.recordTestResult(sessionId, "phy_ports_lenses_tray", TestStatus.WARNING,
                    TestMethod.GUIDED_MANUAL, "Dust or smudges visible inside camera lens glass", disclaimer);
            updatedTests++;
        }

        if (lastInput.liquidIndicatorTriggered) {
            viewModel.recordTestResult(sessionId, "phy_opening_liquid", TestStatus.FAIL,
                    TestMethod.GUIDED_MANUAL, "LCI triggered pink/red (liquid exposure)", disclaimer);
            updatedTests++;
        } else if (lastInput.screwMarksOrGlueLift || lastInput.dustUnderCameraLens || lastInput.panicLogAlert) {
            String obs = (lastInput.screwMarksOrGlueLift ? "Prior opening clues. " : "")
                    + (lastInput.dustUnderCameraLens ? "Dust inside lens. " : "")
                    + (lastInput.panicLogAlert ? "iPhone panic-full/ResetCounter clue." : "");
            viewModel.recordTestResult(sessionId, "phy_opening_liquid", TestStatus.WARNING,
                    TestMethod.GUIDED_MANUAL, obs.trim(), disclaimer);
            updatedTests++;
        }

        boolean batHigh = lastInput.batteryStressRisk == BatteryStressAnalyzer.RiskLevel.HIGH
                || lastInput.cycleMismatchRisk == BatteryStressAnalyzer.RiskLevel.HIGH;
        boolean batMod = lastInput.batteryStressRisk == BatteryStressAnalyzer.RiskLevel.MODERATE
                || lastInput.cycleMismatchRisk == BatteryStressAnalyzer.RiskLevel.MODERATE;
        if (batHigh || batMod) {
            String batNote = "Stress risk=" + lastInput.batteryStressRisk.name()
                    + ", Cycle mismatch=" + lastInput.cycleMismatchRisk.name();
            if (lastCycleResult != null) {
                batNote += " | " + lastCycleResult.getExplanation();
            }
            viewModel.recordTestResult(sessionId, "bat_charging_obs", TestStatus.WARNING,
                    TestMethod.GUIDED_MANUAL, batNote, disclaimer);
            updatedTests++;
        }

        String auditSummary = lastAssessment.getRisk().getLabel()
                + " (points=" + lastAssessment.getScore()
                + ", appleParts=" + lastInput.applePartsHistory
                + ", lockFlag=" + lastInput.activationOrCarrierLocked
                + ", panicAlert=" + lastInput.panicLogAlert
                + ", stressRisk=" + lastInput.batteryStressRisk.name()
                + ", cycleRisk=" + lastInput.cycleMismatchRisk.name()
                + ", flaggedTestsUpdated=" + updatedTests + "). " + disclaimer;
        viewModel.recordAuditEvent(sessionId, "ANTI_FRAUD_ASSESSMENT", auditSummary);

        String msg = updatedTests > 0
                ? "Saved " + updatedTests + " flagged test(s) + audit assessment to session."
                : "Logged LOW OBSERVED FLAGS assessment to session audit trail (unperformed tests left untouched).";
        Snackbar.make(anchor, msg, Snackbar.LENGTH_LONG).show();
    }

    private String buildCombinedSummary() {
        StringBuilder sb = new StringBuilder();
        if (lastAssessment != null) {
            sb.append(lastAssessment.formatSummary());
        }
        if (lastCycleResult != null) {
            sb.append("\n\nBattery Age vs Cycles: ")
                    .append(lastCycleResult.getRiskLevel().getLabel())
                    .append(" — ")
                    .append(lastCycleResult.getExplanation());
        }
        if (lastPanicReport != null) {
            sb.append("\n\niPhone Panic Log Analysis:\n")
                    .append(lastPanicReport.formatText());
        }
        return sb.toString().trim();
    }

    private String selectedApplePartsHistory() {
        int id = binding.cgAppleParts.getCheckedChipId();
        if (id == R.id.chipPartsNone) return "NONE";
        if (id == R.id.chipPartsGenuine) return "GENUINE";
        if (id == R.id.chipPartsUsed) return "USED";
        if (id == R.id.chipPartsUnknown) return "UNKNOWN";
        if (id == R.id.chipPartsFinish) return "FINISH_REPAIR";
        return "NA";
    }

    private BatteryStressAnalyzer.RiskLevel selectedStressRisk() {
        int id = binding.cgStressRisk.getCheckedChipId();
        if (id == R.id.chipStressLow) return BatteryStressAnalyzer.RiskLevel.LOW;
        if (id == R.id.chipStressModerate) return BatteryStressAnalyzer.RiskLevel.MODERATE;
        if (id == R.id.chipStressHigh) return BatteryStressAnalyzer.RiskLevel.HIGH;
        return BatteryStressAnalyzer.RiskLevel.INCONCLUSIVE;
    }

    private void applyOverallRiskPill(TextView view, AntiTamperEvaluator.OverallRisk risk) {
        view.setText(risk.getLabel());
        Context ctx = requireContext();
        switch (risk) {
            case HIGH_RISK:
                view.setTextColor(ContextCompat.getColor(ctx, R.color.pp_status_fail));
                view.setBackgroundTintList(ColorStateList.valueOf(ContextCompat.getColor(ctx, R.color.pp_status_fail_bg)));
                break;
            case CAUTION:
                view.setTextColor(ContextCompat.getColor(ctx, R.color.pp_status_warning));
                view.setBackgroundTintList(ColorStateList.valueOf(ContextCompat.getColor(ctx, R.color.pp_status_warning_bg)));
                break;
            case LOW_FLAGS:
            default:
                view.setTextColor(ContextCompat.getColor(ctx, R.color.pp_status_pass));
                view.setBackgroundTintList(ColorStateList.valueOf(ContextCompat.getColor(ctx, R.color.pp_status_pass_bg)));
                break;
        }
    }

    private int colorForRisk(BatteryStressAnalyzer.RiskLevel level) {
        Context ctx = requireContext();
        switch (level) {
            case HIGH:
                return ContextCompat.getColor(ctx, R.color.pp_status_fail);
            case MODERATE:
                return ContextCompat.getColor(ctx, R.color.pp_status_warning);
            case LOW:
                return ContextCompat.getColor(ctx, R.color.pp_status_pass);
            default:
                return ContextCompat.getColor(ctx, R.color.pp_text_secondary);
        }
    }

    private static boolean hasAnyText(EditText et) {
        return et.getText() != null && !et.getText().toString().trim().isEmpty();
    }

    private static int parsePositiveInt(EditText et, int fallback) {
        if (et.getText() == null) {
            return fallback;
        }
        String raw = et.getText().toString().trim();
        if (raw.isEmpty()) {
            return fallback;
        }
        try {
            return Integer.parseInt(raw);
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
