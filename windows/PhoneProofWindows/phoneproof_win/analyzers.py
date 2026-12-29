"""Offline anti-fraud, battery stress, iOS IORegistry battery, and panic-full .ips analyzers.

HONESTY GUARANTEE: No software tool can definitively prove or disprove a skilled display IC
transfer or a replacement cell spot-welded onto an original BMS board. Outputs are risk clues only.
"""

from __future__ import annotations

from dataclasses import dataclass, field
from typing import Any

MAX_LOG_CHARS = 262_144


@dataclass(frozen=True)
class StressResult:
    risk_level: str  # LOW | MODERATE | HIGH | INCONCLUSIVE
    test_status: str  # PASS | WARNING | NOT_TESTED
    percent_drop: int
    drop_per_3min: float
    voltage_sag_mv: int
    temp_rise_c: float
    summary: str


@dataclass(frozen=True)
class CycleMismatchResult:
    risk_level: str
    explanation: str


@dataclass(frozen=True)
class IosBatteryEvaluation:
    cycle_count: int | None
    design_capacity_mah: int | None
    nominal_capacity_mah: int | None
    raw_max_capacity_mah: int | None
    voltage_mv: int | None
    temperature_c: float | None
    instant_amperage_ma: int | None
    serial: str
    calculated_health_pct: float | None
    risk_level: str
    summary: str


@dataclass(frozen=True)
class PanicFinding:
    severity: str  # HIGH | WARN | INFO
    subsystem: str
    clue: str


@dataclass(frozen=True)
class PanicAnalysisReport:
    panic_detected: bool
    bug_type: str
    summary: str
    findings: list[PanicFinding] = field(default_factory=list)

    def format_text(self) -> str:
        lines = [self.summary]
        if self.bug_type:
            lines.append(f"Log bug_type: {self.bug_type}")
        for f in self.findings:
            lines.append(f"[{f.severity}] {f.subsystem}: {f.clue}")
        lines.append("Disclaimer: Known panic-log signatures are technician clues only; verify physically.")
        return "\n".join(lines)


@dataclass
class IntakeInput:
    oled_grey_glow: bool = False
    thick_chin_or_bad_corners: bool = False
    poor_tilt_or_dim: bool = False
    true_tone_missing: bool = False
    apple_parts_history: str = "NA"  # NA | NONE | GENUINE | USED | UNKNOWN | FINISH_REPAIR
    activation_or_carrier_locked: bool = False
    screw_marks_or_glue_lift: bool = False
    liquid_indicator_triggered: bool = False
    dust_under_camera_lens: bool = False
    panic_log_alert: bool = False
    battery_stress_risk: str = "INCONCLUSIVE"
    cycle_mismatch_risk: str = "INCONCLUSIVE"
    bootloader_unlocked: bool = False


@dataclass(frozen=True)
class TamperAssessment:
    risk: str  # LOW OBSERVED FLAGS | CAUTION — VERIFY CAREFULLY | HIGH TAMPER / REPAIR RISK
    score: int
    flags: list[str]

    def format_summary(self) -> str:
        lines = [f"Intake Risk Assessment: {self.risk} (risk points={self.score})"]
        if not self.flags:
            lines.append("• No visual or software tamper flags marked.")
        else:
            for fl in self.flags:
                lines.append(f"• {fl}")
        lines.append(
            "LIMITATION: Even from a Windows PC, software cannot definitively detect a skilled "
            "display IC transfer or a replacement battery cell welded onto an original BMS board."
        )
        return "\n".join(lines)


def evaluate_stress_test(
    start_pct: int,
    end_pct: int,
    start_mv: int,
    end_mv: int,
    start_temp_c: float,
    end_temp_c: float,
    duration_seconds: int,
    was_charging: bool,
) -> StressResult:
    if was_charging:
        return StressResult(
            "INCONCLUSIVE",
            "NOT_TESTED",
            0,
            0.0,
            0,
            0.0,
            "Inconclusive: charger was connected. Unplug charger and re-run stress test.",
        )
    if duration_seconds < 60 or start_pct < 0 or end_pct < 0:
        return StressResult(
            "INCONCLUSIVE",
            "NOT_TESTED",
            max(0, start_pct - end_pct),
            0.0,
            (start_mv - end_mv) if (start_mv > 0 and end_mv > 0) else 0,
            end_temp_c - start_temp_c,
            f"Inconclusive: run for at least 60 seconds unplugged (ran {duration_seconds}s).",
        )
    pct_drop = max(0, start_pct - end_pct)
    drop_per_3m = pct_drop * (180.0 / duration_seconds)
    mv_sag = (start_mv - end_mv) if (start_mv > 0 and end_mv > 0) else 0
    temp_rise = end_temp_c - start_temp_c
    metrics = (
        f"Duration {duration_seconds}s | Drop {pct_drop}% ({drop_per_3m:.1f}%/3m) | "
        f"Sag {mv_sag} mV | Temp {start_temp_c:.1f}->{end_temp_c:.1f}°C (+{temp_rise:.1f}°C)"
    )
    if mv_sag >= 250 or drop_per_3m >= 6.0 or temp_rise >= 6.0 or end_temp_c >= 45.0:
        return StressResult(
            "HIGH",
            "WARNING",
            pct_drop,
            drop_per_3m,
            mv_sag,
            temp_rise,
            f"{metrics} — HIGH RISK: steep voltage sag, fast drain, or heat spike (possible aged/boosted cell).",
        )
    if mv_sag >= 150 or drop_per_3m >= 4.0 or temp_rise >= 4.0:
        return StressResult(
            "MODERATE",
            "WARNING",
            pct_drop,
            drop_per_3m,
            mv_sag,
            temp_rise,
            f"{metrics} — MODERATE: noticeable sag/drain; compare age vs cycles and inspect physically.",
        )
    return StressResult(
        "LOW",
        "PASS",
        pct_drop,
        drop_per_3m,
        mv_sag,
        temp_rise,
        f"{metrics} — Stable under short load (cannot rule out reprogrammed BMS or quality cell swap).",
    )


def evaluate_age_vs_cycles(
    age_months: int,
    reported_health_pct: int,
    reported_cycles: int,
) -> CycleMismatchResult:
    if age_months <= 0 or reported_health_pct <= 0 or reported_cycles < 0:
        return CycleMismatchResult(
            "INCONCLUSIVE",
            "Enter device age (months), reported health %, and cycle count to evaluate mismatch.",
        )
    if age_months >= 18 and reported_health_pct >= 97 and reported_cycles <= 40:
        return CycleMismatchResult(
            "HIGH",
            f"HIGH RISK: {age_months}-month-old phone showing {reported_health_pct}% / "
            f"{reported_cycles} cycles is unusually fresh — genuine recent swap OR BMS boost/reset.",
        )
    if age_months >= 12 and reported_health_pct >= 99 and reported_cycles <= 25:
        return CycleMismatchResult(
            "MODERATE",
            f"MODERATE: Very low cycles ({reported_cycles}) and {reported_health_pct}% on a "
            f"{age_months}-month-old device. Confirm First-Use date and test under load.",
        )
    if reported_health_pct >= 98 and reported_cycles >= 350:
        return CycleMismatchResult(
            "HIGH",
            f"HIGH RISK: {reported_health_pct}% health alongside {reported_cycles} cycles is "
            "inconsistent with normal lithium wear (possible boosted/edited SOH reading).",
        )
    if reported_health_pct < 80:
        return CycleMismatchResult(
            "MODERATE",
            f"Reported health is below 80% ({reported_health_pct}%) — factor battery replacement into price.",
        )
    return CycleMismatchResult(
        "LOW",
        f"Reported age/cycles/health appear plausible ({age_months} mo, {reported_cycles} cycles, "
        f"{reported_health_pct}%). Cannot rule out a fresh cell welded onto an original BMS.",
    )


def analyze_ios_battery_dict(raw: dict[str, Any], ios_reported_pct: int | None = None) -> IosBatteryEvaluation:
    """Parse an AppleSmartBattery / diagnostics IORegistry dictionary honestly."""
    def _int(key: str) -> int | None:
        v = raw.get(key)
        if isinstance(v, bool) or v is None:
            return None
        try:
            return int(v)
        except (TypeError, ValueError):
            return None

    cycles = _int("CycleCount")
    design = _int("DesignCapacity")
    nominal = _int("NominalChargeCapacity")
    raw_max = _int("AppleRawMaxCapacity") or _int("FullChargeCapacity")
    voltage = _int("Voltage")
    amperage = _int("InstantAmperage")
    temp_raw = _int("Temperature")
    temp_c = (temp_raw / 100.0) if (temp_raw is not None and temp_raw > 200) else (
        temp_raw / 10.0 if temp_raw is not None else None
    )
    serial = str(raw.get("Serial") or raw.get("BatterySerialNumber") or "").strip()

    actual_num = nominal or raw_max
    calc_pct: float | None = None
    if design and design > 0 and actual_num and actual_num > 0:
        calc_pct = round((actual_num * 100.0) / design, 1)

    risk = "LOW"
    notes: list[str] = []
    if calc_pct is not None and ios_reported_pct is not None and (ios_reported_pct - calc_pct) >= 8.0:
        risk = "HIGH"
        notes.append(
            f"iOS Settings reports {ios_reported_pct}% while IORegistry ratio is {calc_pct:.1f}% "
            f"({ios_reported_pct - calc_pct:.1f}% gap — verify possible BMS boost/calibration mismatch!)."
        )
    if calc_pct is not None and cycles is not None:
        if calc_pct >= 98.0 and cycles >= 350:
            risk = "HIGH"
            notes.append(f"IORegistry shows {calc_pct:.1f}% with {cycles} cycles (unusually high SOH for cycle count).")
        elif calc_pct < 80.0:
            if risk == "LOW":
                risk = "MODERATE"
            notes.append(f"Real design-ratio health is below 80% ({calc_pct:.1f}%).")
    if cycles is not None and cycles >= 800 and risk == "LOW":
        risk = "MODERATE"
        notes.append(f"High cycle count ({cycles} cycles) — degraded peak capacity expected.")

    if not any([cycles is not None, design is not None, actual_num is not None]):
        risk = "INCONCLUSIVE"
        summary = "IORegistry battery dictionary did not expose cycle/capacity metrics on this iOS build."
    else:
        parts = []
        if cycles is not None:
            parts.append(f"Cycles: {cycles}")
        if design is not None:
            parts.append(f"Design: {design} mAh")
        if nominal is not None:
            parts.append(f"Nominal: {nominal} mAh")
        elif raw_max is not None:
            parts.append(f"MaxCap: {raw_max} mAh")
        if calc_pct is not None:
            parts.append(f"Calc Health: {calc_pct:.1f}%")
        if voltage is not None:
            parts.append(f"Voltage: {voltage} mV")
        if temp_c is not None:
            parts.append(f"Temp: {temp_c:.1f}°C")
        if serial:
            parts.append(f"BatSN: {serial}")
        summary = " | ".join(parts)
        if notes:
            summary += " — " + " ".join(notes)
        else:
            summary += " — Note: A cell welded to an original BMS board can still spoof CycleCount/SOH."

    return IosBatteryEvaluation(
        cycle_count=cycles,
        design_capacity_mah=design,
        nominal_capacity_mah=nominal,
        raw_max_capacity_mah=raw_max,
        voltage_mv=voltage,
        temperature_c=temp_c,
        instant_amperage_ma=amperage,
        serial=serial,
        calculated_health_pct=calc_pct,
        risk_level=risk,
        summary=summary,
    )


def analyze_panic_log(raw_text: str) -> PanicAnalysisReport:
    if not raw_text or not raw_text.strip():
        return PanicAnalysisReport(
            False, "", "Empty log text — pick or paste an iOS panic-full .ips file.", []
        )
    text = raw_text[:MAX_LOG_CHARS]
    lower = text.lower()
    findings: list[PanicFinding] = []

    bug_type = ""
    if '"bug_type":"210"' in lower or '"bug_type": "210"' in lower or "panic-full" in lower:
        bug_type = "210 (panic-full)"
    elif '"bug_type":"115"' in lower or '"bug_type": "115"' in lower or "resetcounter" in lower:
        bug_type = "115 (ResetCounter)"

    if "thermalmonitord" in lower and any(k in lower for k in ("prs0", "mic1", "tg0b", "tg0v")):
        findings.append(
            PanicFinding(
                "HIGH",
                "Charging-Port / Lower Flex",
                "thermalmonitord reported missing/failed prs0, mic1, or TG0x sensor — classic cause of 3-minute reboots (damaged/aftermarket charging port flex or liquid damage).",
            )
        )
    if "thermalmonitord" in lower and any(k in lower for k in ("mic2", "aop", "spkr")):
        findings.append(
            PanicFinding(
                "HIGH",
                "Earpiece / Front Sensor Flex",
                "thermalmonitord referenced mic2/AOP/speaker — check front sensor/earpiece flex (frequently damaged during screen swaps).",
            )
        )
    if "missing sensor" in lower or ("i2c" in lower and "panic" in lower):
        findings.append(
            PanicFinding(
                "HIGH",
                "I²C / Disconnected Sensor",
                "Missing sensor or I²C error detected — check disconnected/torn flex cables or aftermarket part compatibility.",
            )
        )
    if "smc panic" in lower or "gas gauge" in lower or ("battery" in lower and "panic" in lower):
        findings.append(
            PanicFinding(
                "HIGH",
                "Battery / BMS / SMC",
                "SMC/gas-gauge/battery fault clue — often linked to bad battery flex, poor spot-weld/cell swap, or board-side SWI line fault.",
            )
        )
    if "ans2" in lower or "nvme" in lower or ("nand" in lower and "panic" in lower):
        findings.append(
            PanicFinding(
                "HIGH",
                "Storage / NAND / Logic Board",
                "NAND/NVMe/ANS2 panic signature — serious logic-board or storage repair risk.",
            )
        )
    if any(k in lower for k in ("pearl", "romeo", "juliet", "savage")):
        findings.append(
            PanicFinding(
                "WARN",
                "Face ID / TrueDepth Module",
                "TrueDepth/Face ID component referenced in log — verify Face ID unlock thoroughly.",
            )
        )
    if "baseband" in lower or "pcie" in lower or ("wlan" in lower and "panic" in lower):
        findings.append(
            PanicFinding(
                "WARN",
                "Baseband / Wi-Fi / RF Board",
                "Baseband/PCIe/WLAN panic clue — inspect cellular signal, Wi-Fi stability, and sandwich-board drop history.",
            )
        )
    if "userspace watchdog timeout" in lower:
        findings.append(
            PanicFinding(
                "HIGH",
                "Userspace Watchdog Timeout",
                "System watchdog forced reboot (common with disconnected flex, thermalmonitord timeout, or power-rail issue).",
            )
        )

    if bug_type == "115 (ResetCounter)" and not findings:
        findings.append(
            PanicFinding(
                "WARN",
                "ResetCounter",
                "Unexpected reset event logged. Check how many ResetCounter / panic-full entries exist.",
            )
        )

    is_panic = bool(bug_type) or ("panicstring" in lower) or bool(findings)
    if is_panic and not findings:
        findings.append(
            PanicFinding(
                "WARN",
                "Generic Kernel Panic",
                "Panic header found, but no specific flex keyword matched — inspect full panicString manually.",
            )
        )

    if not is_panic:
        summary = "No panic-full or ResetCounter signature found in provided text."
    else:
        summary = f"ALERT: Panic/Reset indicators detected ({len(findings)} clue(s)) — inspect hardware carefully before buying!"
    return PanicAnalysisReport(is_panic, bug_type, summary, findings)


def evaluate_anti_tamper(inp: IntakeInput) -> TamperAssessment:
    score = 0
    flags: list[str] = []

    if inp.oled_grey_glow:
        score += 4
        flags.append("Display glows grey/blue on #000000 black (strong sign of LCD copy on OLED model).")
    if inp.thick_chin_or_bad_corners:
        score += 3
        flags.append("Thick bottom chin or mismatched rounded corners (aftermarket panel clue).")
    if inp.poor_tilt_or_dim:
        score += 2
        flags.append("Off-angle color shift or low max brightness (possible aftermarket display).")
    if inp.true_tone_missing:
        score += 2
        flags.append("True Tone / auto-brightness missing or erratic.")
    if inp.apple_parts_history == "UNKNOWN":
        score += 4
        flags.append("Apple Parts & Service History reports UNKNOWN part.")
    elif inp.apple_parts_history == "FINISH_REPAIR":
        score += 3
        flags.append("Apple Parts & Service History shows FINISH REPAIR (uncalibrated/locked part risk).")
    elif inp.apple_parts_history == "USED":
        score += 1
        flags.append("Apple Parts & Service History shows USED genuine part (previously repaired).")
    elif inp.apple_parts_history == "GENUINE":
        score += 1
        flags.append("Apple Parts & Service History shows GENUINE replacement part (serviced previously).")
    if inp.activation_or_carrier_locked:
        score += 5
        flags.append("Activation Lock / Find My / Carrier / EMI Lock active — DO NOT BUY until cleared.")
    if inp.screw_marks_or_glue_lift:
        score += 2
        flags.append("Screw tool marks, adhesive residue, or frame/screen lift (likely opened).")
    if inp.liquid_indicator_triggered:
        score += 4
        flags.append("Liquid Contact Indicator (LCI) triggered pink/red (liquid exposure).")
    if inp.dust_under_camera_lens:
        score += 2
        flags.append("Dust or smudges inside camera lens (likely opened/resealed).")
    if inp.panic_log_alert:
        score += 4
        flags.append("iPhone panic-full / ResetCounter alert detected in analytics log.")
    if inp.bootloader_unlocked:
        score += 3
        flags.append("Android bootloader is UNLOCKED / verified-boot not green (software tamper / warranty risk).")
    if inp.battery_stress_risk == "HIGH":
        score += 3
        flags.append("Battery stress test showed HIGH sag/drain/heat risk (possible aged/boosted cell).")
    elif inp.battery_stress_risk == "MODERATE":
        score += 1
        flags.append("Battery stress test showed MODERATE sag/drain.")
    if inp.cycle_mismatch_risk == "HIGH":
        score += 3
        flags.append("Age vs Cycle Count / Health % strongly suspicious (possible BMS reset/boost).")
    elif inp.cycle_mismatch_risk == "MODERATE":
        score += 1
        flags.append("Age vs Cycle Count / Health % warrants closer inspection.")

    if score >= 4:
        risk = "HIGH TAMPER / REPAIR RISK"
    elif score >= 2:
        risk = "CAUTION — VERIFY CAREFULLY"
    else:
        risk = "LOW OBSERVED FLAGS"
    return TamperAssessment(risk, score, flags)
