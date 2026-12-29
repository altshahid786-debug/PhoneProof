"""Platform-independent PhoneProof v1.0.0 data contracts and 29-test catalog for Windows."""

from __future__ import annotations

import time
import uuid
from dataclasses import dataclass, field
from enum import Enum
from typing import Any

from . import APP_VERSION, SCHEMA_VERSION


class ControllerPlatform(str, Enum):
    ANDROID = "ANDROID"
    IOS = "IOS"
    WINDOWS = "WINDOWS"


class TargetPlatform(str, Enum):
    ANDROID = "ANDROID"
    IOS = "IOS"
    UNKNOWN = "UNKNOWN"


class TransportMode(str, Enum):
    NONE = "NONE"
    USB_DESCRIPTOR_ONLY = "USB_DESCRIPTOR_ONLY"
    USB_ADB_AUTHORIZED = "USB_ADB_AUTHORIZED"
    GUIDED_MANUAL = "GUIDED_MANUAL"


class TestCategory(str, Enum):
    DEVICE = "DEVICE"
    BATTERY = "BATTERY"
    DISPLAY = "DISPLAY"
    TOUCHSCREEN = "TOUCHSCREEN"
    AUDIO = "AUDIO"
    CAMERA = "CAMERA"
    SENSORS = "SENSORS"
    CONNECTIVITY = "CONNECTIVITY"
    PHYSICAL = "PHYSICAL"
    FUNCTIONAL = "FUNCTIONAL"


class TestStatus(str, Enum):
    PASS = "PASS"
    FAIL = "FAIL"
    WARNING = "WARNING"
    NOT_TESTED = "NOT_TESTED"
    UNAVAILABLE = "UNAVAILABLE"


class TestMethod(str, Enum):
    USB_DESCRIPTOR = "USB_DESCRIPTOR"
    AUTOMATED_ADB = "AUTOMATED_ADB"
    GUIDED_MANUAL = "GUIDED_MANUAL"
    VISUAL_REFERENCE = "VISUAL_REFERENCE"
    UNAVAILABLE = "UNAVAILABLE"


class AvailabilityStatus(str, Enum):
    AVAILABLE = "AVAILABLE"
    RESTRICTED = "RESTRICTED"
    UNAVAILABLE = "UNAVAILABLE"
    NOT_COLLECTED = "NOT_COLLECTED"


class InspectionStatus(str, Enum):
    CREATED = "CREATED"
    CONNECTING = "CONNECTING"
    AWAITING_AUTHORIZATION = "AWAITING_AUTHORIZATION"
    IN_PROGRESS = "IN_PROGRESS"
    PAUSED_DISCONNECTED = "PAUSED_DISCONNECTED"
    COMPLETED = "COMPLETED"
    CANCELLED = "CANCELLED"


def now_epoch_ms() -> int:
    return int(time.time() * 1000)


def new_uuid() -> str:
    return str(uuid.uuid4())


# Exact 1:1 mirror of docs/contracts/v1.0.0/test-catalog-v1.json (29 tests)
TEST_CATALOG: list[dict[str, Any]] = [
    {"id": "dev_usb_descriptor", "category": "DEVICE", "name": "USB Descriptor Detection", "defaultMethod": "USB_DESCRIPTOR", "requiresAdb": False},
    {"id": "dev_identification", "category": "DEVICE", "name": "Device Identification & Model", "defaultMethod": "AUTOMATED_ADB", "requiresAdb": True},
    {"id": "dev_android_build", "category": "DEVICE", "name": "Android Version & Build Info", "defaultMethod": "AUTOMATED_ADB", "requiresAdb": True},
    {"id": "dev_cpu_info", "category": "DEVICE", "name": "CPU Architecture & Processor", "defaultMethod": "AUTOMATED_ADB", "requiresAdb": True},
    {"id": "dev_ram_info", "category": "DEVICE", "name": "RAM Capacity & Availability", "defaultMethod": "AUTOMATED_ADB", "requiresAdb": True},
    {"id": "dev_storage_info", "category": "DEVICE", "name": "Internal Storage Summary", "defaultMethod": "AUTOMATED_ADB", "requiresAdb": True},
    {"id": "bat_telemetry", "category": "BATTERY", "name": "Battery Level, Voltage & Temperature", "defaultMethod": "AUTOMATED_ADB", "requiresAdb": True},
    {"id": "bat_health_state", "category": "BATTERY", "name": "Charging State & Exposed Health", "defaultMethod": "AUTOMATED_ADB", "requiresAdb": True},
    {"id": "bat_charging_obs", "category": "BATTERY", "name": "Charging Behaviour Observation", "defaultMethod": "GUIDED_MANUAL", "requiresAdb": False},
    {"id": "dsp_uniformity", "category": "DISPLAY", "name": "Black / White / Grey / RGB Uniformity", "defaultMethod": "VISUAL_REFERENCE", "requiresAdb": False},
    {"id": "dsp_burn_in", "category": "DISPLAY", "name": "Burn-In & Image Retention Check", "defaultMethod": "GUIDED_MANUAL", "requiresAdb": False},
    {"id": "dsp_brightness", "category": "DISPLAY", "name": "Brightness & Auto-Brightness Check", "defaultMethod": "GUIDED_MANUAL", "requiresAdb": False},
    {"id": "tch_zones", "category": "TOUCHSCREEN", "name": "Edges, Dead-Zone & Drag Tracking", "defaultMethod": "GUIDED_MANUAL", "requiresAdb": False},
    {"id": "tch_multitouch", "category": "TOUCHSCREEN", "name": "Multi-Touch & Gesture Responsiveness", "defaultMethod": "GUIDED_MANUAL", "requiresAdb": False},
    {"id": "aud_speaker", "category": "AUDIO", "name": "Speaker & Earpiece Playback Check", "defaultMethod": "GUIDED_MANUAL", "requiresAdb": False},
    {"id": "aud_microphone", "category": "AUDIO", "name": "Microphone Recording & Distortion Check", "defaultMethod": "GUIDED_MANUAL", "requiresAdb": False},
    {"id": "cam_rear", "category": "CAMERA", "name": "Rear Camera, Autofocus & Flash", "defaultMethod": "GUIDED_MANUAL", "requiresAdb": False},
    {"id": "cam_front_video", "category": "CAMERA", "name": "Front Camera & Video Recording", "defaultMethod": "GUIDED_MANUAL", "requiresAdb": False},
    {"id": "sns_adb_inventory", "category": "SENSORS", "name": "Sensor Hardware Inventory", "defaultMethod": "AUTOMATED_ADB", "requiresAdb": True},
    {"id": "sns_rotation_proximity", "category": "SENSORS", "name": "Proximity & Auto-Rotate Guided Check", "defaultMethod": "GUIDED_MANUAL", "requiresAdb": False},
    {"id": "con_usb_link", "category": "CONNECTIVITY", "name": "USB Data Link & Interface Readiness", "defaultMethod": "USB_DESCRIPTOR", "requiresAdb": False},
    {"id": "con_wifi_bt", "category": "CONNECTIVITY", "name": "Wi-Fi & Bluetooth Status", "defaultMethod": "AUTOMATED_ADB", "requiresAdb": True},
    {"id": "con_network_sim_gps", "category": "CONNECTIVITY", "name": "SIM, Cellular & GPS Guided Check", "defaultMethod": "GUIDED_MANUAL", "requiresAdb": False},
    {"id": "phy_glass_frame", "category": "PHYSICAL", "name": "Display Glass, Back Glass & Frame", "defaultMethod": "GUIDED_MANUAL", "requiresAdb": False},
    {"id": "phy_ports_lenses_tray", "category": "PHYSICAL", "name": "Camera Lenses, Charging Port & SIM Tray", "defaultMethod": "GUIDED_MANUAL", "requiresAdb": False},
    {"id": "phy_opening_liquid", "category": "PHYSICAL", "name": "Prior Opening & Liquid Damage Indicators", "defaultMethod": "GUIDED_MANUAL", "requiresAdb": False},
    {"id": "fnc_buttons_vibe", "category": "FUNCTIONAL", "name": "Power, Volume Buttons & Vibration", "defaultMethod": "GUIDED_MANUAL", "requiresAdb": False},
    {"id": "fnc_biometrics", "category": "FUNCTIONAL", "name": "Fingerprint Sensor & Face Unlock", "defaultMethod": "GUIDED_MANUAL", "requiresAdb": False},
    {"id": "fnc_nfc_wireless", "category": "FUNCTIONAL", "name": "NFC & Wireless Charging Check", "defaultMethod": "GUIDED_MANUAL", "requiresAdb": False},
]

TEST_CATALOG_BY_ID: dict[str, dict[str, Any]] = {t["id"]: t for t in TEST_CATALOG}


@dataclass
class InspectionBundle:
    inspection_id: str
    device_label: str
    status: str = InspectionStatus.IN_PROGRESS.value
    technician_name: str = ""
    consent_granted: bool = True
    consent_timestamp_ms: int | None = None
    connection_summary: str = ""
    notes: str = ""
    created_at_ms: int = field(default_factory=now_epoch_ms)
    updated_at_ms: int = field(default_factory=now_epoch_ms)
    completed_at_ms: int | None = None
    controller_platform: str = ControllerPlatform.WINDOWS.value
    controller_os_version: str = "Windows"
    controller_app_version: str = APP_VERSION
    controller_usb_host_supported: bool = True
    target_platform: str = TargetPlatform.UNKNOWN.value
    transport_mode: str = TransportMode.GUIDED_MANUAL.value
    cap_usb_descriptor: bool = True
    cap_adb_shell: bool = False
    cap_guided_manual: bool = True
    collected_fields: dict[str, dict[str, Any]] = field(default_factory=dict)
    results: list[dict[str, Any]] = field(default_factory=list)
    evidence: list[dict[str, Any]] = field(default_factory=list)
    audit_events: list[dict[str, Any]] = field(default_factory=list)
    report: dict[str, Any] | None = None

    @staticmethod
    def create_with_catalog(
        device_label: str,
        target_platform: TargetPlatform = TargetPlatform.UNKNOWN,
        technician_name: str = "",
        connection_summary: str = "",
        notes: str = "",
        transport_mode: TransportMode = TransportMode.GUIDED_MANUAL,
        os_version: str = "Windows",
    ) -> "InspectionBundle":
        now = now_epoch_ms()
        session_id = new_uuid()
        results: list[dict[str, Any]] = []
        for t in TEST_CATALOG:
            requires_adb = bool(t["requiresAdb"])
            results.append(
                {
                    "resultId": new_uuid(),
                    "testId": t["id"],
                    "category": t["category"],
                    "testName": t["name"],
                    "status": TestStatus.UNAVAILABLE.value if requires_adb else TestStatus.NOT_TESTED.value,
                    "testMethod": t["defaultMethod"],
                    "expectedValue": "",
                    "actualValue": "",
                    "technicianNotes": "",
                    "errorInfo": "Automated transport not executed yet." if requires_adb else "",
                    "evidenceReference": "",
                    "timestampEpochMs": now,
                }
            )
        return InspectionBundle(
            inspection_id=session_id,
            device_label=device_label.strip() or "Inspected Device",
            technician_name=technician_name.strip(),
            consent_granted=True,
            consent_timestamp_ms=now,
            connection_summary=connection_summary,
            notes=notes,
            created_at_ms=now,
            updated_at_ms=now,
            controller_os_version=os_version,
            target_platform=target_platform.value,
            transport_mode=transport_mode.value,
            cap_adb_shell=(transport_mode == TransportMode.USB_ADB_AUTHORIZED),
            results=results,
            audit_events=[
                {
                    "id": new_uuid(),
                    "inspectionId": session_id,
                    "eventType": "SESSION_CREATED",
                    "summary": f"Session created on PhoneProof Windows ({target_platform.value}).",
                    "timestampEpochMs": now,
                }
            ],
        )

    def set_result(
        self,
        test_id: str,
        status: TestStatus | str,
        method: TestMethod | str,
        actual_value: str = "",
        notes: str = "",
        error_info: str = "",
    ) -> None:
        status_val = status.value if isinstance(status, TestStatus) else str(status)
        method_val = method.value if isinstance(method, TestMethod) else str(method)
        now = now_epoch_ms()
        self.updated_at_ms = now
        for r in self.results:
            if r["testId"] == test_id:
                r["status"] = status_val
                r["testMethod"] = method_val
                r["actualValue"] = actual_value
                if notes:
                    r["technicianNotes"] = notes
                r["errorInfo"] = error_info
                r["timestampEpochMs"] = now
                return
        cat_item = TEST_CATALOG_BY_ID.get(test_id)
        if cat_item:
            self.results.append(
                {
                    "resultId": new_uuid(),
                    "testId": test_id,
                    "category": cat_item["category"],
                    "testName": cat_item["name"],
                    "status": status_val,
                    "testMethod": method_val,
                    "expectedValue": "",
                    "actualValue": actual_value,
                    "technicianNotes": notes,
                    "errorInfo": error_info,
                    "evidenceReference": "",
                    "timestampEpochMs": now,
                }
            )

    def add_field(
        self,
        key: str,
        value: str | int | float | bool | None,
        method: TestMethod = TestMethod.USB_DESCRIPTOR,
        availability: AvailabilityStatus = AvailabilityStatus.AVAILABLE,
        limitations: str = "",
    ) -> None:
        entry: dict[str, Any] = {
            "value": value,
            "collectionMethod": method.value,
            "availabilityStatus": availability.value,
            "collectedAtEpochMs": now_epoch_ms(),
        }
        if limitations:
            entry["limitations"] = limitations
        self.collected_fields[key] = entry

    def add_audit(self, event_type: str, summary: str) -> None:
        now = now_epoch_ms()
        self.updated_at_ms = now
        self.audit_events.append(
            {
                "id": new_uuid(),
                "inspectionId": self.inspection_id,
                "eventType": event_type,
                "summary": summary,
                "timestampEpochMs": now,
            }
        )

    def to_contract_dict(self) -> dict[str, Any]:
        return {
            "schemaVersion": SCHEMA_VERSION,
            "exportedAtEpochMs": now_epoch_ms(),
            "inspection": {
                "id": self.inspection_id,
                "deviceLabel": self.device_label,
                "technicianName": self.technician_name,
                "status": self.status,
                "consentGranted": self.consent_granted,
                "consentTimestampEpochMs": self.consent_timestamp_ms,
                "connectionSummary": self.connection_summary,
                "notes": self.notes,
                "createdAtEpochMs": self.created_at_ms,
                "updatedAtEpochMs": self.updated_at_ms,
                "completedAtEpochMs": self.completed_at_ms,
            },
            "controller": {
                "platform": self.controller_platform,
                "osVersion": self.controller_os_version,
                "appVersion": self.controller_app_version,
                "usbHostSupported": self.controller_usb_host_supported,
            },
            "target": {
                "platform": self.target_platform,
                "transportMode": self.transport_mode,
                "capabilities": {
                    "usbDescriptorRead": self.cap_usb_descriptor,
                    "adbReadOnlyShell": self.cap_adb_shell,
                    "guidedManual": self.cap_guided_manual,
                },
                "collectedFields": self.collected_fields,
            },
            "results": self.results,
            "evidence": self.evidence,
            "auditEvents": self.audit_events,
            "report": self.report,
        }

    @staticmethod
    def from_contract_dict(data: dict[str, Any]) -> "InspectionBundle":
        if data.get("schemaVersion") != SCHEMA_VERSION:
            raise ValueError(f"Unsupported schemaVersion: {data.get('schemaVersion')!r}")
        insp = data["inspection"]
        ctrl = data["controller"]
        tgt = data["target"]
        caps = tgt.get("capabilities", {})
        return InspectionBundle(
            inspection_id=str(insp["id"]),
            device_label=str(insp["deviceLabel"]),
            status=str(insp.get("status", InspectionStatus.IN_PROGRESS.value)),
            technician_name=str(insp.get("technicianName", "")),
            consent_granted=bool(insp.get("consentGranted", False)),
            consent_timestamp_ms=insp.get("consentTimestampEpochMs"),
            connection_summary=str(insp.get("connectionSummary", "")),
            notes=str(insp.get("notes", "")),
            created_at_ms=int(insp.get("createdAtEpochMs", now_epoch_ms())),
            updated_at_ms=int(insp.get("updatedAtEpochMs", now_epoch_ms())),
            completed_at_ms=insp.get("completedAtEpochMs"),
            controller_platform=str(ctrl.get("platform", "ANDROID")),
            controller_os_version=str(ctrl.get("osVersion", "")),
            controller_app_version=str(ctrl.get("appVersion", "")),
            controller_usb_host_supported=bool(ctrl.get("usbHostSupported", False)),
            target_platform=str(tgt.get("platform", TargetPlatform.UNKNOWN.value)),
            transport_mode=str(tgt.get("transportMode", TransportMode.GUIDED_MANUAL.value)),
            cap_usb_descriptor=bool(caps.get("usbDescriptorRead", False)),
            cap_adb_shell=bool(caps.get("adbReadOnlyShell", False)),
            cap_guided_manual=bool(caps.get("guidedManual", True)),
            collected_fields=dict(tgt.get("collectedFields", {})),
            results=list(data.get("results", [])),
            evidence=list(data.get("evidence", [])),
            audit_events=list(data.get("auditEvents", [])),
            report=data.get("report"),
        )
