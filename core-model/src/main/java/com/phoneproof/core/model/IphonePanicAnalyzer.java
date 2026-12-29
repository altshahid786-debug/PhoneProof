package com.phoneproof.core.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Offline parser for Apple iOS panic-full / ResetCounter (.ips) analytics logs.
 *
 * Zero jailbreak, zero undocumented USB protocols, zero network upload.
 * Seller shares or exports a log from Settings -> Privacy & Security -> Analytics & Improvements
 * -> Analytics Data. Findings are documented repair-bench clues, NOT definitive diagnoses.
 */
public final class IphonePanicAnalyzer {

    public static final class Finding {
        private final String severity; // HIGH, WARN, INFO
        private final String subsystem;
        private final String clue;

        public Finding(String severity, String subsystem, String clue) {
            this.severity = severity;
            this.subsystem = subsystem;
            this.clue = clue;
        }

        public String getSeverity() {
            return severity;
        }

        public String getSubsystem() {
            return subsystem;
        }

        public String getClue() {
            return clue;
        }
    }

    public static final class AnalysisReport {
        private final boolean panicDetected;
        private final String bugType;
        private final String summary;
        private final List<Finding> findings;

        public AnalysisReport(boolean panicDetected, String bugType, String summary, List<Finding> findings) {
            this.panicDetected = panicDetected;
            this.bugType = bugType;
            this.summary = summary;
            this.findings = Collections.unmodifiableList(findings);
        }

        public boolean isPanicDetected() {
            return panicDetected;
        }

        public String getBugType() {
            return bugType;
        }

        public String getSummary() {
            return summary;
        }

        public List<Finding> getFindings() {
            return findings;
        }

        public String formatText() {
            StringBuilder sb = new StringBuilder();
            sb.append(summary).append('\n');
            if (!bugType.isEmpty()) {
                sb.append("Log bug_type: ").append(bugType).append('\n');
            }
            for (Finding f : findings) {
                sb.append("[").append(f.getSeverity()).append("] ")
                        .append(f.getSubsystem()).append(": ")
                        .append(f.getClue()).append('\n');
            }
            sb.append("Disclaimer: Known panic-log signatures are technician clues only; verify physically before purchase.");
            return sb.toString().trim();
        }
    }

    private IphonePanicAnalyzer() {
    }

    public static AnalysisReport analyze(String rawText) {
        if (rawText == null || rawText.trim().isEmpty()) {
            return new AnalysisReport(
                    false, "", "Empty log text — paste or pick an iOS panic-full .ips file.",
                    Collections.emptyList()
            );
        }

        String text = rawText.length() > 262_144 ? rawText.substring(0, 262_144) : rawText;
        String lower = text.toLowerCase(Locale.ROOT);
        List<Finding> findings = new ArrayList<>();

        String bugType = "";
        if (lower.contains("\"bug_type\":\"210\"") || lower.contains("\"bug_type\": \"210\"")
                || lower.contains("panic-full")) {
            bugType = "210 (panic-full)";
        } else if (lower.contains("\"bug_type\":\"115\"") || lower.contains("\"bug_type\": \"115\"")
                || lower.contains("resetcounter")) {
            bugType = "115 (ResetCounter)";
        }

        // Charging-port / bottom mic / pressure sensor flex (very common ~3-min reboot fault!)
        if (lower.contains("thermalmonitord")
                && (lower.contains("prs0") || lower.contains("mic1") || lower.contains("tg0b") || lower.contains("tg0v"))) {
            findings.add(new Finding("HIGH", "Charging-Port / Lower Flex",
                    "thermalmonitord reported missing/failed prs0, mic1, or TG0x sensor — classic cause of 3-minute reboots (damaged/aftermarket charging port flex or liquid damage)."));
        }

        // Proximity / earpiece / front sensor flex
        if (lower.contains("thermalmonitord") && (lower.contains("mic2") || lower.contains("aop") || lower.contains("spkr"))) {
            findings.add(new Finding("HIGH", "Earpiece / Front Sensor Flex",
                    "thermalmonitord referenced mic2/AOP/speaker — check front sensor/earpiece flex (frequently damaged during screen swaps)."));
        }

        // Missing sensor / I2C bus failure
        if (lower.contains("missing sensor") || lower.contains("i2c") && lower.contains("panic")) {
            findings.add(new Finding("HIGH", "I²C / Disconnected Sensor",
                    "Missing sensor or I²C error detected — check disconnected/torn flex cables or aftermarket part compatibility."));
        }

        // Battery BMS / gas gauge / SMC
        if (lower.contains("smc panic") || lower.contains("gas gauge") || lower.contains("battery") && lower.contains("panic")) {
            findings.add(new Finding("HIGH", "Battery / BMS / SMC",
                    "SMC/gas-gauge/battery fault clue — often linked to bad battery flex, poor spot-weld/cell swap, or board-side SWI line fault."));
        }

        // NAND / NVMe / ANS2 / Storage
        if (lower.contains("ans2") || lower.contains("nvme") || lower.contains("nand") && lower.contains("panic")) {
            findings.add(new Finding("HIGH", "Storage / NAND / Logic Board",
                    "NAND/NVMe/ANS2 panic signature — serious logic-board or storage repair risk."));
        }

        // Face ID / Pearl / Dot Projector
        if (lower.contains("pearl") || lower.contains("romeo") || lower.contains("juliet") || lower.contains("savage")) {
            findings.add(new Finding("WARN", "Face ID / TrueDepth Module",
                    "TrueDepth/Face ID component referenced in log — verify Face ID unlock thoroughly."));
        }

        // Baseband / RF / Wi-Fi / PCIe
        if (lower.contains("baseband") || lower.contains("pcie") || (lower.contains("wlan") && lower.contains("panic"))) {
            findings.add(new Finding("WARN", "Baseband / Wi-Fi / RF Board",
                    "Baseband/PCIe/WLAN panic clue — inspect cellular signal, Wi-Fi stability, and sandwich-board drop history."));
        }

        // General userspace watchdog / 180s reboot
        if (lower.contains("userspace watchdog timeout")) {
            findings.add(new Finding("HIGH", "Userspace Watchdog Timeout",
                    "System watchdog forced reboot (common with disconnected flex, thermalmonitord timeout, or power-rail issue)."));
        }

        if ("115 (ResetCounter)".equals(bugType) && findings.isEmpty()) {
            findings.add(new Finding("WARN", "ResetCounter",
                    "Unexpected reset event logged. Check how many ResetCounter / panic-full entries exist in Analytics Data."));
        }

        boolean isPanic = !bugType.isEmpty() || lower.contains("panicstring") || !findings.isEmpty();
        if (isPanic && findings.isEmpty()) {
            findings.add(new Finding("WARN", "Generic Kernel Panic",
                    "Panic header found, but no specific flex keyword matched — inspect full panicString manually."));
        }

        String summary;
        if (!isPanic) {
            summary = "No panic-full or ResetCounter signature found in provided text.";
        } else {
            summary = "ALERT: Panic/Reset indicators detected (" + findings.size() + " clue(s)) — inspect hardware carefully before buying!";
        }

        return new AnalysisReport(isPanic, bugType, summary, findings);
    }
}
