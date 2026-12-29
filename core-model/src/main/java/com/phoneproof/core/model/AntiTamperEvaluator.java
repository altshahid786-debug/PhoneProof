package com.phoneproof.core.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Combines anti-tamper, display IC-swap, battery-boost, and iPhone official history observations
 * into an honest pre-purchase Risk Summary.
 *
 * Explicitly NEVER claims a device is "100% original guaranteed" — skilled IC swaps and BMS
 * reprogramming can evade software-only checks.
 */
public final class AntiTamperEvaluator {

    public enum OverallRisk {
        LOW_FLAGS("LOW OBSERVED FLAGS"),
        CAUTION("CAUTION — VERIFY CAREFULLY"),
        HIGH_RISK("HIGH TAMPER / REPAIR RISK");

        private final String label;

        OverallRisk(String label) {
            this.label = label;
        }

        public String getLabel() {
            return label;
        }
    }

    public static final class IntakeInput {
        public boolean oledShowsGreyGlow;       // Copy LCD on OLED phone
        public boolean thickChinOrBadCorners;   // Aftermarket panel geometry
        public boolean poorTiltOrDimBrightness; // Copy display color/brightness
        public boolean trueToneOrAutoBrightMissing;
        public String applePartsHistory;        // NONE, GENUINE, USED, UNKNOWN, FINISH_REPAIR, NA
        public boolean activationOrCarrierLocked;
        public boolean screwMarksOrGlueLift;
        public boolean liquidIndicatorTriggered;
        public boolean dustUnderCameraLens;
        public boolean panicLogAlert;
        public BatteryStressAnalyzer.RiskLevel batteryStressRisk;
        public BatteryStressAnalyzer.RiskLevel cycleMismatchRisk;
    }

    public static final class Assessment {
        private final OverallRisk risk;
        private final int score;
        private final List<String> flags;

        public Assessment(OverallRisk risk, int score, List<String> flags) {
            this.risk = risk;
            this.score = score;
            this.flags = Collections.unmodifiableList(flags);
        }

        public OverallRisk getRisk() {
            return risk;
        }

        public int getScore() {
            return score;
        }

        public List<String> getFlags() {
            return flags;
        }

        public String formatSummary() {
            StringBuilder sb = new StringBuilder();
            sb.append("Intake Risk Assessment: ").append(risk.getLabel())
                    .append(" (risk points=").append(score).append(")\n");
            if (flags.isEmpty()) {
                sb.append("• No visual or software tamper flags marked.\n");
            } else {
                for (String f : flags) {
                    sb.append("• ").append(f).append('\n');
                }
            }
            sb.append("LIMITATION: Software cannot definitively detect a display IC transfer or BMS/cell swap welded to an original board.");
            return sb.toString().trim();
        }
    }

    private AntiTamperEvaluator() {
    }

    public static Assessment evaluate(IntakeInput in) {
        int score = 0;
        List<String> flags = new ArrayList<>();

        if (in.oledShowsGreyGlow) {
            score += 4;
            flags.add("Display glows grey/blue on #000000 black (strong sign of LCD copy on OLED model).");
        }
        if (in.thickChinOrBadCorners) {
            score += 3;
            flags.add("Thick bottom chin or mismatched rounded corners (aftermarket panel clue).");
        }
        if (in.poorTiltOrDimBrightness) {
            score += 2;
            flags.add("Off-angle color shift or low max brightness (possible aftermarket display).");
        }
        if (in.trueToneOrAutoBrightMissing) {
            score += 2;
            flags.add("True Tone / auto-brightness missing or erratic.");
        }
        if ("UNKNOWN".equals(in.applePartsHistory)) {
            score += 4;
            flags.add("Apple Parts & Service History reports UNKNOWN part.");
        } else if ("FINISH_REPAIR".equals(in.applePartsHistory)) {
            score += 3;
            flags.add("Apple Parts & Service History shows FINISH REPAIR (uncalibrated/locked part risk).");
        } else if ("USED".equals(in.applePartsHistory)) {
            score += 1;
            flags.add("Apple Parts & Service History shows USED genuine part (previously repaired).");
        } else if ("GENUINE".equals(in.applePartsHistory)) {
            score += 1;
            flags.add("Apple Parts & Service History shows GENUINE replacement part (serviced previously).");
        }
        if (in.activationOrCarrierLocked) {
            score += 5;
            flags.add("Activation Lock / Find My / Carrier Lock active — DO NOT BUY until cleared.");
        }
        if (in.screwMarksOrGlueLift) {
            score += 2;
            flags.add("Screw tool marks, adhesive residue, or frame/screen lift (likely opened).");
        }
        if (in.liquidIndicatorTriggered) {
            score += 4;
            flags.add("Liquid Contact Indicator (LCI) triggered pink/red (liquid exposure).");
        }
        if (in.dustUnderCameraLens) {
            score += 2;
            flags.add("Dust or smudges inside camera lens (likely opened/resealed).");
        }
        if (in.panicLogAlert) {
            score += 4;
            flags.add("iPhone panic-full / ResetCounter alert detected in analytics log.");
        }
        if (in.batteryStressRisk == BatteryStressAnalyzer.RiskLevel.HIGH) {
            score += 3;
            flags.add("Battery stress test showed HIGH sag/drain/heat risk (possible aged/boosted cell).");
        } else if (in.batteryStressRisk == BatteryStressAnalyzer.RiskLevel.MODERATE) {
            score += 1;
            flags.add("Battery stress test showed MODERATE sag/drain.");
        }
        if (in.cycleMismatchRisk == BatteryStressAnalyzer.RiskLevel.HIGH) {
            score += 3;
            flags.add("Age vs Cycle Count / Health % strongly suspicious (possible BMS reset/boost).");
        } else if (in.cycleMismatchRisk == BatteryStressAnalyzer.RiskLevel.MODERATE) {
            score += 1;
            flags.add("Age vs Cycle Count / Health % warrants closer inspection.");
        }

        OverallRisk risk;
        if (score >= 4) {
            risk = OverallRisk.HIGH_RISK;
        } else if (score >= 2) {
            risk = OverallRisk.CAUTION;
        } else {
            risk = OverallRisk.LOW_FLAGS;
        }
        return new Assessment(risk, score, flags);
    }
}
