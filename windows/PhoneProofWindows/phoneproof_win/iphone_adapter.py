"""Legitimate USB iPhone diagnostics adapter for Windows (and cross-platform dev/test).

Uses external CLI tools strictly as subprocesses over Apple's normal 'Trust This Computer'
pairing flow:
  1) Primary: `pymobiledevice3` (GPL-3.0, installed separately by user via `uv tool install pymobiledevice3`
     or `pip install pymobiledevice3` — keeps this app decoupled and free of GPL bundling).
  2) Fallback: `libimobiledevice` (`idevice_id`, `ideviceinfo`, `idevicediagnostics`, `idevicecrashreport`).

Zero jailbreak, zero Developer Mode, zero undocumented exploits, zero private user files copied.
"""

from __future__ import annotations

import json
import pathlib
import plistlib
import shutil
import subprocess
import tempfile
from dataclasses import dataclass, field
from typing import Any

from .analyzers import IosBatteryEvaluation, PanicAnalysisReport, analyze_ios_battery_dict, analyze_panic_log
from .models import (
    AvailabilityStatus,
    InspectionBundle,
    TargetPlatform,
    TestMethod,
    TestStatus,
    TransportMode,
)

SUBPROCESS_TIMEOUT_SEC = 18


@dataclass
class IosPanicFileResult:
    filename: str
    report: PanicAnalysisReport


@dataclass
class IphoneScanResult:
    tool_used: str = "NONE"  # pymobiledevice3 | libimobiledevice | NONE
    connected: bool = False
    trusted: bool = False
    device_label: str = ""
    product_type: str = ""
    model_number: str = ""
    region_info: str = ""
    ios_version: str = ""
    build_version: str = ""
    hardware_model: str = ""
    cpu_architecture: str = ""
    activation_state: str = ""
    is_supervised: bool | None = None
    battery_eval: IosBatteryEvaluation | None = None
    panic_files: list[IosPanicFileResult] = field(default_factory=list)
    errors: list[str] = field(default_factory=list)
    limitations: list[str] = field(default_factory=list)
    raw_fields: dict[str, str] = field(default_factory=dict)

    def to_dict(self) -> dict[str, Any]:
        return {
            "toolUsed": self.tool_used,
            "connected": self.connected,
            "trusted": self.trusted,
            "deviceLabel": self.device_label,
            "productType": self.product_type,
            "modelNumber": self.model_number,
            "regionInfo": self.region_info,
            "iosVersion": self.ios_version,
            "buildVersion": self.build_version,
            "hardwareModel": self.hardware_model,
            "cpuArchitecture": self.cpu_architecture,
            "activationState": self.activation_state,
            "isSupervised": self.is_supervised,
            "battery": self.battery_eval.summary if self.battery_eval else "UNAVAILABLE",
            "panicAlerts": [
                {"file": p.filename, "bugType": p.report.bug_type, "summary": p.report.summary}
                for p in self.panic_files
                if p.report.panic_detected
            ],
            "errors": self.errors,
            "limitations": self.limitations,
        }

    def to_inspection_bundle(self, os_version: str = "Windows", technician: str = "") -> InspectionBundle:
        label = self.device_label or self.product_type or "Connected iPhone"
        summary = f"USB iOS ({self.tool_used}) | iOS {self.ios_version} ({self.build_version})"
        bundle = InspectionBundle.create_with_catalog(
            device_label=label,
            target_platform=TargetPlatform.IOS,
            technician_name=technician,
            connection_summary=summary if self.connected else "No trusted iPhone connected",
            transport_mode=TransportMode.USB_DESCRIPTOR_ONLY if self.connected else TransportMode.GUIDED_MANUAL,
            os_version=os_version,
        )
        bundle.set_result(
            "dev_usb_descriptor",
            TestStatus.PASS if self.connected else TestStatus.UNAVAILABLE,
            TestMethod.USB_DESCRIPTOR,
            f"{self.product_type} ({self.tool_used})" if self.connected else "",
            "Requires normal Apple 'Trust This Computer' confirmation.",
        )
        if self.connected and self.trusted:
            bundle.set_result(
                "dev_identification",
                TestStatus.PASS,
                TestMethod.USB_DESCRIPTOR,
                f"{label} | {self.product_type} | {self.model_number}{self.region_info}",
                "Read via lockdownd over USB (no jailbreak).",
            )
            bundle.add_field("productType", self.product_type)
            bundle.add_field("modelNumber", self.model_number)
            bundle.add_field("regionInfo", self.region_info)
            if self.activation_state:
                bundle.add_field("activationState", self.activation_state)
            if self.is_supervised is not None:
                bundle.add_field("isSupervised", self.is_supervised)
            bundle.set_result(
                "dev_android_build",
                TestStatus.PASS,
                TestMethod.USB_DESCRIPTOR,
                f"iOS {self.ios_version} ({self.build_version})",
                "iOS version/build read via lockdownd.",
            )
            if self.cpu_architecture:
                bundle.set_result(
                    "dev_cpu_info",
                    TestStatus.PASS,
                    TestMethod.USB_DESCRIPTOR,
                    self.cpu_architecture,
                    f"Hardware model: {self.hardware_model}",
                )
            if self.battery_eval:
                has_bat = self.battery_eval.cycle_count is not None or self.battery_eval.design_capacity_mah is not None
                bat_status = (
                    TestStatus.UNAVAILABLE
                    if not has_bat
                    else (TestStatus.WARNING if self.battery_eval.risk_level in ("HIGH", "MODERATE") else TestStatus.PASS)
                )
                bundle.set_result(
                    "bat_telemetry",
                    bat_status,
                    TestMethod.USB_DESCRIPTOR,
                    self.battery_eval.summary,
                    "IORegistry AppleSmartBattery read over USB; cannot guarantee original cell welded to original BMS.",
                )
                bundle.set_result(
                    "bat_health_state",
                    bat_status,
                    TestMethod.USB_DESCRIPTOR,
                    f"Risk={self.battery_eval.risk_level} | Calc={self.battery_eval.calculated_health_pct}% | Cycles={self.battery_eval.cycle_count}",
                    "Verify alongside Settings -> Battery -> Battery Health & Charging.",
                )
            panic_hits = [p for p in self.panic_files if p.report.panic_detected]
            if panic_hits:
                bundle.set_result(
                    "phy_opening_liquid",
                    TestStatus.WARNING,
                    TestMethod.USB_DESCRIPTOR,
                    f"{len(panic_hits)} panic-full/ResetCounter log(s) pulled over USB: "
                    + ", ".join(p.filename for p in panic_hits[:5]),
                    " | ".join(p.report.summary for p in panic_hits[:2]),
                )
                bundle.add_audit(
                    "IOS_PANIC_LOGS_FOUND",
                    f"USB crash-log scan flagged {len(panic_hits)} panic/reset log(s).",
                )
            else:
                bundle.add_audit(
                    "IOS_USB_SCAN",
                    f"Scanned {len(self.panic_files)} pulled panic/reset file(s); no panic-full signature matched.",
                )
        for lim in self.limitations:
            bundle.add_audit("IOS_LIMITATION", lim)
        return bundle


def _run(cmd: list[str], timeout: int = SUBPROCESS_TIMEOUT_SEC) -> tuple[int, str, str]:
    try:
        proc = subprocess.run(
            cmd,
            capture_output=True,
            text=True,
            encoding="utf-8",
            errors="replace",
            timeout=timeout,
            check=False,
        )
        return proc.returncode, proc.stdout or "", proc.stderr or ""
    except FileNotFoundError:
        return 127, "", f"Executable not found: {cmd[0]}"
    except subprocess.TimeoutExpired:
        return 124, "", f"Timed out after {timeout}s: {' '.join(cmd[:3])}"
    except OSError as exc:
        return 1, "", str(exc)


def parse_kv_output(text: str) -> dict[str, str]:
    out: dict[str, str] = {}
    for line in text.splitlines():
        if ":" not in line:
            continue
        k, v = line.split(":", 1)
        key = k.strip()
        val = v.strip()
        if key:
            out[key] = val
    return out


def parse_battery_json_or_plist(raw_text: str) -> dict[str, Any]:
    raw_text = raw_text.strip()
    if not raw_text:
        return {}
    try:
        obj = json.loads(raw_text)
        if isinstance(obj, dict):
            return obj
    except json.JSONDecodeError:
        pass
    try:
        obj = plistlib.loads(raw_text.encode("utf-8", errors="ignore"))
        if isinstance(obj, dict):
            # Nested IORegistry plist shape from idevicediagnostics
            if "IORegistry" in obj and isinstance(obj["IORegistry"], dict):
                return obj["IORegistry"]
            return obj
    except Exception:
        pass
    return {}


def _scan_panic_dir(folder: pathlib.Path) -> list[IosPanicFileResult]:
    found: list[IosPanicFileResult] = []
    for path in sorted(folder.rglob("*")):
        if not path.is_file():
            continue
        lname = path.name.lower()
        if not (lname.endswith(".ips") or lname.endswith(".panic") or "panic-full" in lname or "resetcounter" in lname):
            continue
        try:
            content = path.read_text(encoding="utf-8", errors="replace")[:262_144]
        except OSError:
            continue
        report = analyze_panic_log(content)
        found.append(IosPanicFileResult(filename=path.name, report=report))
        if len(found) >= 25:
            break
    return found


def detect_available_ios_tool() -> str:
    if shutil.which("pymobiledevice3"):
        return "pymobiledevice3"
    if shutil.which("idevice_id") and shutil.which("ideviceinfo"):
        return "libimobiledevice"
    return "NONE"


def detect_and_scan_iphone(pull_crash_logs: bool = True) -> IphoneScanResult:
    result = IphoneScanResult()
    result.limitations.append(
        "Even over USB on Windows, software cannot definitively detect a skilled display IC transfer "
        "or a fresh battery cell welded onto an original BMS board."
    )
    result.limitations.append(
        "Paired factory part serials are restricted by Apple on newer iOS builds; unavailable keys are "
        "never fabricated."
    )

    tool = detect_available_ios_tool()
    result.tool_used = tool
    if tool == "NONE":
        result.errors.append(
            "No iOS USB CLI found. On Windows: install Apple Devices (or iTunes) for the Apple Mobile Device "
            "USB driver, then install pymobiledevice3 (`uv tool install pymobiledevice3` or `pip install pymobiledevice3`) "
            "OR add libimobiledevice (`idevice_id`, `ideviceinfo`, `idevicediagnostics`, `idevicecrashreport`) to PATH."
        )
        return result

    if tool == "pymobiledevice3":
        return _scan_with_pymobiledevice3(result, pull_crash_logs)
    return _scan_with_libimobiledevice(result, pull_crash_logs)


def _apply_lockdown_dict(result: IphoneScanResult, info: dict[str, Any]) -> None:
    result.trusted = True
    result.device_label = str(info.get("DeviceName") or info.get("MarketingName") or info.get("ProductType") or "iPhone")
    result.product_type = str(info.get("ProductType") or "")
    result.model_number = str(info.get("ModelNumber") or "")
    result.region_info = str(info.get("RegionInfo") or "")
    result.ios_version = str(info.get("ProductVersion") or "")
    result.build_version = str(info.get("BuildVersion") or "")
    result.hardware_model = str(info.get("HardwareModel") or "")
    result.cpu_architecture = str(info.get("CPUArchitecture") or "")
    result.activation_state = str(info.get("ActivationState") or "")
    for key in (
        "DeviceName",
        "ProductType",
        "ModelNumber",
        "RegionInfo",
        "ProductVersion",
        "BuildVersion",
        "HardwareModel",
        "CPUArchitecture",
        "ActivationState",
        "Color",
        "DeviceColor",
        "DeviceEnclosureColor",
        "WiFiAddress",
        "BluetoothAddress",
        "BasebandVersion",
        "ProductionSOC",
    ):
        if key in info and info[key] is not None:
            # Redact hardware MAC addresses from summary exports for customer privacy
            if key in ("WiFiAddress", "BluetoothAddress"):
                result.raw_fields[key] = "[present — redacted for privacy]"
            else:
                result.raw_fields[key] = str(info[key])
    sup = info.get("IsSupervised")
    if isinstance(sup, bool):
        result.is_supervised = sup


def _scan_with_pymobiledevice3(result: IphoneScanResult, pull_crash_logs: bool) -> IphoneScanResult:
    rc, out, err = _run(["pymobiledevice3", "usbmux", "list"])
    if rc != 0:
        result.errors.append(f"usbmux list failed: {err.strip() or out.strip()}")
        return result
    try:
        devices = json.loads(out)
    except json.JSONDecodeError:
        devices = []
    if not devices:
        result.errors.append("No iPhone detected over USB. Unlock iPhone, connect data cable, and tap 'Trust This Computer'.")
        return result
    result.connected = True

    rc, out, err = _run(["pymobiledevice3", "lockdown", "info"])
    if rc != 0:
        result.errors.append(
            "iPhone connected, but lockdownd read failed (tap 'Trust This Computer' & enter passcode): "
            + (err.strip() or out.strip())
        )
        return result
    try:
        info = json.loads(out)
        if isinstance(info, dict):
            _apply_lockdown_dict(result, info)
    except json.JSONDecodeError:
        result.errors.append("Could not parse JSON from `pymobiledevice3 lockdown info`.")
        return result

    # Battery IORegistry read (no jailbreak, no Developer Mode!)
    rc, bout, berr = _run(["pymobiledevice3", "diagnostics", "battery", "single"])
    if rc == 0 and bout.strip():
        bdict = parse_battery_json_or_plist(bout)
        result.battery_eval = analyze_ios_battery_dict(bdict)
    else:
        rc2, bout2, _ = _run(["pymobiledevice3", "diagnostics", "ioregistry", "--entry-class", "AppleSmartBattery"])
        if rc2 == 0 and bout2.strip():
            bdict = parse_battery_json_or_plist(bout2)
            result.battery_eval = analyze_ios_battery_dict(bdict)
        else:
            result.errors.append(
                f"Battery IORegistry unavailable on this iOS/driver combo: {berr.strip() or 'no output'}"
            )

    if pull_crash_logs:
        with tempfile.TemporaryDirectory(prefix="phoneproof_ips_") as tmp:
            tmp_path = pathlib.Path(tmp)
            # Only pull reports; clean up automatically when context exits (never keep user logs around)
            rc3, _, cerr = _run(
                ["pymobiledevice3", "crash", "pull", str(tmp_path), "--match", "panic-full"],
                timeout=25,
            )
            _run(
                ["pymobiledevice3", "crash", "pull", str(tmp_path), "--match", "ResetCounter"],
                timeout=25,
            )
            if rc3 != 0 and cerr.strip():
                result.limitations.append(
                    f"Automatic crash-log pull reported: {cerr.strip()[:160]} — you can still pick .ips files manually in the Anti-Fraud tab."
                )
            result.panic_files = _scan_panic_dir(tmp_path)

    return result


def _scan_with_libimobiledevice(result: IphoneScanResult, pull_crash_logs: bool) -> IphoneScanResult:
    rc, out, err = _run(["idevice_id", "-l"])
    if rc != 0 or not out.strip():
        result.errors.append(
            "No iPhone detected via libimobiledevice. Unlock iPhone, connect data cable, and tap 'Trust This Computer'. "
            + err.strip()
        )
        return result
    result.connected = True

    rc, out, err = _run(["ideviceinfo"])
    if rc != 0 or not out.strip():
        result.errors.append("iPhone connected, but ideviceinfo failed (Trust prompt pending?): " + err.strip())
        return result
    info = parse_kv_output(out)
    _apply_lockdown_dict(result, info)

    rc, bout, berr = _run(["idevicediagnostics", "ioregentry", "AppleSmartBattery"])
    if rc == 0 and bout.strip():
        bdict = parse_battery_json_or_plist(bout)
        result.battery_eval = analyze_ios_battery_dict(bdict)
    else:
        result.errors.append(f"Battery IORegistry read failed: {berr.strip() or 'unavailable'}")

    if pull_crash_logs and shutil.which("idevicecrashreport"):
        with tempfile.TemporaryDirectory(prefix="phoneproof_ips_") as tmp:
            tmp_path = pathlib.Path(tmp)
            rc3, _, cerr = _run(["idevicecrashreport", "-k", str(tmp_path)], timeout=25)
            if rc3 != 0 and cerr.strip():
                result.limitations.append(f"idevicecrashreport warning: {cerr.strip()[:160]}")
            result.panic_files = _scan_panic_dir(tmp_path)

    return result
