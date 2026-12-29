"""Read-only Android USB diagnostics adapter for Windows using strict ADB & optional Fastboot allowlists.

Zero destructive commands, zero root, zero bypasses, zero private customer files/IMEI/SSID/MAC.
If Developer Options / USB Debugging is OFF, the user should use PhoneProof Agent APK over the
local PC Sync Bridge (zero Developer Mode, UPI-safe).
"""

from __future__ import annotations

import re
import shutil
import subprocess
from dataclasses import dataclass, field
from typing import Any

from .models import (
    InspectionBundle,
    TargetPlatform,
    TestMethod,
    TestStatus,
    TransportMode,
)

# Strict read-only allowlist (never shell-chained with user input)
ALLOWED_GETPROPS = (
    "ro.product.manufacturer",
    "ro.product.model",
    "ro.product.device",
    "ro.build.version.release",
    "ro.build.version.sdk",
    "ro.build.version.security_patch",
    "ro.build.display.id",
    "ro.product.cpu.abi",
    "ro.boot.flash.locked",
    "ro.boot.verifiedbootstate",
    "ro.boot.warranty_bit",
)

TIMEOUT_SEC = 12


@dataclass
class AndroidScanResult:
    adb_available: bool = False
    fastboot_available: bool = False
    adb_connected: bool = False
    fastboot_connected: bool = False
    device_label: str = ""
    props: dict[str, str] = field(default_factory=dict)
    battery_summary: str = ""
    battery_health_label: str = ""
    battery_cycles: int | None = None
    ram_summary: str = ""
    storage_summary: str = ""
    display_summary: str = ""
    sensor_count: int = 0
    wifi_state: str = "UNAVAILABLE"
    bt_state: str = "UNAVAILABLE"
    bootloader_unlocked: bool = False
    fastboot_vars: dict[str, str] = field(default_factory=dict)
    errors: list[str] = field(default_factory=list)

    def to_dict(self) -> dict[str, Any]:
        return {
            "adbAvailable": self.adb_available,
            "fastbootAvailable": self.fastboot_available,
            "adbConnected": self.adb_connected,
            "fastbootConnected": self.fastboot_connected,
            "deviceLabel": self.device_label,
            "props": self.props,
            "batterySummary": self.battery_summary,
            "batteryHealth": self.battery_health_label,
            "batteryCycles": self.battery_cycles,
            "ramSummary": self.ram_summary,
            "storageSummary": self.storage_summary,
            "displaySummary": self.display_summary,
            "sensorCount": self.sensor_count,
            "wifiState": self.wifi_state,
            "btState": self.bt_state,
            "bootloaderUnlocked": self.bootloader_unlocked,
            "fastbootVars": self.fastboot_vars,
            "errors": self.errors,
        }

    def to_inspection_bundle(self, os_version: str = "Windows", technician: str = "") -> InspectionBundle:
        label = self.device_label or "Android Device"
        mode = TransportMode.USB_ADB_AUTHORIZED if self.adb_connected else TransportMode.GUIDED_MANUAL
        summary = (
            f"Windows ADB read-only | {label}"
            if self.adb_connected
            else ("Fastboot read-only getvar" if self.fastboot_connected else "ADB unavailable — use PhoneProof Agent")
        )
        bundle = InspectionBundle.create_with_catalog(
            device_label=label,
            target_platform=TargetPlatform.ANDROID,
            technician_name=technician,
            connection_summary=summary,
            transport_mode=mode,
            os_version=os_version,
        )
        if self.adb_connected:
            bundle.set_result("dev_usb_descriptor", TestStatus.PASS, TestMethod.USB_DESCRIPTOR, "Authorized ADB device")
            bundle.set_result("dev_identification", TestStatus.PASS, TestMethod.AUTOMATED_ADB, label)
            ver = self.props.get("ro.build.version.release", "")
            sdk = self.props.get("ro.build.version.sdk", "")
            patch = self.props.get("ro.build.version.security_patch", "")
            if ver or sdk:
                bundle.set_result(
                    "dev_android_build",
                    TestStatus.PASS,
                    TestMethod.AUTOMATED_ADB,
                    f"Android {ver} (API {sdk}) • Patch {patch}",
                    self.props.get("ro.build.display.id", ""),
                )
            if self.props.get("ro.product.cpu.abi"):
                bundle.set_result("dev_cpu_info", TestStatus.PASS, TestMethod.AUTOMATED_ADB, self.props["ro.product.cpu.abi"])
            if self.ram_summary:
                bundle.set_result("dev_ram_info", TestStatus.PASS, TestMethod.AUTOMATED_ADB, self.ram_summary)
            if self.storage_summary:
                bundle.set_result("dev_storage_info", TestStatus.PASS, TestMethod.AUTOMATED_ADB, self.storage_summary)
            if self.battery_summary:
                bundle.set_result("bat_telemetry", TestStatus.PASS, TestMethod.AUTOMATED_ADB, self.battery_summary)
            if self.battery_health_label:
                bundle.set_result("bat_health_state", TestStatus.PASS, TestMethod.AUTOMATED_ADB, self.battery_health_label)
            bundle.set_result(
                "sns_adb_inventory",
                TestStatus.PASS if self.sensor_count > 0 else TestStatus.UNAVAILABLE,
                TestMethod.AUTOMATED_ADB,
                f"{self.sensor_count} sensors reported via dumpsys sensorservice",
            )
            bundle.set_result(
                "con_wifi_bt",
                TestStatus.PASS if (self.wifi_state != "UNAVAILABLE" or self.bt_state != "UNAVAILABLE") else TestStatus.UNAVAILABLE,
                TestMethod.AUTOMATED_ADB,
                f"Wi-Fi={self.wifi_state}, BT={self.bt_state}",
                "Enabled/disabled state only (no SSID/BSSID/MAC read).",
            )
            if self.bootloader_unlocked:
                bundle.set_result(
                    "phy_opening_liquid",
                    TestStatus.WARNING,
                    TestMethod.AUTOMATED_ADB,
                    "Bootloader / verified-boot indicates UNLOCKED state!",
                    "Check ro.boot.flash.locked / ro.boot.verifiedbootstate / Knox warranty_bit.",
                )
                bundle.add_audit("BOOTLOADER_UNLOCKED", "Android bootloader or verified boot is unlocked/non-green.")
        elif self.fastboot_connected:
            bundle.set_result(
                "dev_usb_descriptor",
                TestStatus.PASS,
                TestMethod.USB_DESCRIPTOR,
                f"Fastboot getvar ({len(self.fastboot_vars)} safe vars)",
            )
            if self.bootloader_unlocked:
                bundle.add_audit("FASTBOOT_UNLOCKED", "Fastboot reported unlocked bootloader.")
        return bundle


def _run(cmd: list[str]) -> tuple[int, str, str]:
    try:
        proc = subprocess.run(
            cmd,
            capture_output=True,
            text=True,
            encoding="utf-8",
            errors="replace",
            timeout=TIMEOUT_SEC,
            check=False,
        )
        return proc.returncode, proc.stdout or "", proc.stderr or ""
    except FileNotFoundError:
        return 127, "", f"Not found: {cmd[0]}"
    except subprocess.TimeoutExpired:
        return 124, "", f"Timed out: {' '.join(cmd[:3])}"
    except OSError as exc:
        return 1, "", str(exc)


def parse_dumpsys_battery(text: str) -> tuple[str, str, int | None]:
    kv: dict[str, str] = {}
    for line in text.splitlines():
        if ":" not in line:
            continue
        k, v = line.split(":", 1)
        kv[k.strip().lower()] = v.strip()

    level = kv.get("level", "")
    scale = kv.get("scale", "100")
    voltage = kv.get("voltage", "")
    temp = kv.get("temperature", "")
    health_code = kv.get("health", "")
    cycles_raw = kv.get("cycle count") or kv.get("charge counter")

    health_map = {
        "2": "Good",
        "3": "Overheat",
        "4": "Dead",
        "5": "Over Voltage",
        "6": "Unspecified Failure",
        "7": "Cold",
    }
    health_label = health_map.get(health_code, f"Unknown ({health_code})" if health_code else "")

    parts = []
    if level:
        try:
            pct = round((int(level) * 100.0) / max(1, int(scale)))
            parts.append(f"{pct}%")
        except ValueError:
            parts.append(f"{level}%")
    if voltage:
        parts.append(f"{voltage} mV")
    if temp:
        try:
            parts.append(f"{int(temp) / 10.0:.1f}°C")
        except ValueError:
            pass
    cycles: int | None = None
    if "cycle count" in kv:
        try:
            cycles = int(kv["cycle count"])
            parts.append(f"Cycles: {cycles}")
        except ValueError:
            pass
    elif cycles_raw and kv.get("charge counter"):
        parts.append(f"ChargeCounter: {kv['charge counter']} uAh")
    return " | ".join(parts), health_label, cycles


def parse_meminfo(text: str) -> str:
    total = avail = ""
    for line in text.splitlines():
        if line.startswith("MemTotal:"):
            total = _kb_to_gb(line)
        elif line.startswith("MemAvailable:"):
            avail = _kb_to_gb(line)
    if total and avail:
        return f"{avail} free / {total} total"
    return total


def _kb_to_gb(line: str) -> str:
    m = re.search(r"(\d+)\s*kB", line, re.IGNORECASE)
    if not m:
        return ""
    return f"{int(m.group(1)) / (1024 * 1024):.1f} GB"


def parse_fastboot_getvar(text: str) -> dict[str, str]:
    # Only retain safe non-PII diagnostic bootloader keys
    allow_prefixes = (
        "product",
        "variant",
        "unlocked",
        "secure",
        "slot-count",
        "current-slot",
        "version-bootloader",
        "version-baseband",
        "battery-voltage",
        "battery-soc-ok",
        "off-mode-charge",
        "is-userspace",
    )
    vars_out: dict[str, str] = {}
    for line in text.splitlines():
        clean = line.replace("(bootloader)", "").strip()
        if ":" not in clean:
            continue
        k, v = clean.split(":", 1)
        key = k.strip().lower()
        if any(key == p or key.startswith(p) for p in allow_prefixes):
            vars_out[key] = v.strip()
    return vars_out


def detect_and_scan_android() -> AndroidScanResult:
    res = AndroidScanResult()
    res.adb_available = shutil.which("adb") is not None
    res.fastboot_available = shutil.which("fastboot") is not None

    if not res.adb_available and not res.fastboot_available:
        res.errors.append(
            "Android Platform Tools (`adb` / `fastboot`) not found on PATH. "
            "If you do NOT want to enable Developer Mode (recommended for UPI/banking safety), "
            "use the Connected PC Sync Bridge with PhoneProof Agent APK over Wi-Fi/Hotspot instead!"
        )
        return res

    if res.adb_available:
        rc, out, err = _run(["adb", "devices", "-l"])
        if rc == 0:
            lines = [ln.strip() for ln in out.splitlines()[1:] if ln.strip()]
            authorized = [ln for ln in lines if " device " in f" {ln} "]
            unauthorized = [ln for ln in lines if "unauthorized" in ln]
            if unauthorized and not authorized:
                res.errors.append(
                    "Android phone connected via ADB, waiting for 'Allow USB debugging' tap on phone screen."
                )
            elif authorized:
                res.adb_connected = True
                for key in ALLOWED_GETPROPS:
                    prc, pout, _ = _run(["adb", "shell", "getprop", key])
                    if prc == 0 and pout.strip():
                        res.props[key] = pout.strip()

                mfg = res.props.get("ro.product.manufacturer", "")
                mdl = res.props.get("ro.product.model", "")
                code = res.props.get("ro.product.device", "")
                res.device_label = f"{mfg} {mdl}".strip() + (f" ({code})" if code else "")

                locked = res.props.get("ro.boot.flash.locked", "")
                vboot = res.props.get("ro.boot.verifiedbootstate", "").lower()
                knox = res.props.get("ro.boot.warranty_bit", "")
                if locked == "0" or (vboot and vboot not in ("green",)) or knox == "1":
                    res.bootloader_unlocked = True

                brc, bout, _ = _run(["adb", "shell", "dumpsys", "battery"])
                if brc == 0:
                    res.battery_summary, res.battery_health_label, res.battery_cycles = parse_dumpsys_battery(bout)

                mrc, mout, _ = _run(["adb", "shell", "cat", "/proc/meminfo"])
                if mrc == 0:
                    res.ram_summary = parse_meminfo(mout)

                drc, dout, _ = _run(["adb", "shell", "df", "-h", "/data"])
                if drc == 0:
                    dlines = [ln.strip() for ln in dout.splitlines() if ln.strip()]
                    if len(dlines) >= 2:
                        res.storage_summary = dlines[-1]

                wrc, wout, _ = _run(["adb", "shell", "wm", "size"])
                denc, denout, _ = _run(["adb", "shell", "wm", "density"])
                if wrc == 0 or denc == 0:
                    res.display_summary = f"{wout.strip()} | {denout.strip()}".strip(" |")

                src, sout, _ = _run(["adb", "shell", "dumpsys", "sensorservice"])
                if src == 0:
                    res.sensor_count = sum(1 for ln in sout.splitlines() if "handle=" in ln)

                wfrc, wfout, _ = _run(["adb", "shell", "settings", "get", "global", "wifi_on"])
                if wfrc == 0 and wfout.strip() in ("0", "1"):
                    res.wifi_state = "ENABLED" if wfout.strip() == "1" else "DISABLED"
                btrc, btout, _ = _run(["adb", "shell", "settings", "get", "global", "bluetooth_on"])
                if btrc == 0 and btout.strip() in ("0", "1"):
                    res.bt_state = "ENABLED" if btout.strip() == "1" else "DISABLED"
            else:
                res.errors.append(
                    "No authorized ADB Android device detected. Keep Developer Mode OFF if you use UPI apps — "
                    "use PhoneProof Agent APK + Connected PC Sync Bridge instead!"
                )
        elif err.strip():
            res.errors.append(f"adb error: {err.strip()}")

    if not res.adb_connected and res.fastboot_available:
        frc, fout, _ = _run(["fastboot", "devices"])
        if frc == 0 and fout.strip():
            res.fastboot_connected = True
            gvrc, gvout, gverr = _run(["fastboot", "getvar", "all"])
            # fastboot writes getvar output to stderr on most platforms
            combined = (gvout + "\n" + gverr).strip()
            res.fastboot_vars = parse_fastboot_getvar(combined)
            res.device_label = res.fastboot_vars.get("product", "Fastboot Android Device")
            if res.fastboot_vars.get("unlocked", "").lower() == "yes":
                res.bootloader_unlocked = True

    return res
