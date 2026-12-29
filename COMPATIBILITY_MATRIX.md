# PhoneProof Cross-Platform Compatibility Matrix

> **Status:** `DRAFT — AWAITING REVIEW & APPROVAL`  
> **Rule:** Every capability claim must reflect **supported, documented OS APIs** with **zero companion app**, **zero root/jailbreak**, and **zero undocumented Apple/Android protocols**.

---

## 1. Controller × Target Summary Matrix

| Combination | Direct USB Data Access | Automated Device Telemetry | Automated Read-Only Diagnostics | Guided Manual Inspection | Permitted OS APIs / Protocols | Primary Technical Boundary |
| --- | --- | --- | --- | --- | --- | --- |
| **Android → Android** | **YES** (when controller supports USB Host / OTG + data cable) | **YES** *(Phase 3–4, requires USB debugging ON + owner RSA approval)* | **Partial** (Device, Battery, Sensors inventory, Wi-Fi/BT state; **NOT** display/touch/audio/camera) | **YES** (all 29 checks) | Android `UsbManager` / USB Host API + AOSP ADB bulk protocol (`0xFF/0x42/0x01`) | Charging-only cables, USB-C role negotiation, OEM USB power budgets, disabled USB debugging, Android 10+ restricted IMEI/serial. |
| **Android → iPhone** | **Limited descriptor only** (USB VID `0x05AC` hint; standard PTP photo class if unlocked & trusted) | **NO (`UNAVAILABLE`)** | **NO (`UNAVAILABLE`)** | **YES** (all manual/reference checks; USB descriptor check `PASS`/`WARNING`) | Android `UsbManager` descriptor read only; standard PTP detection | Apple device OS telemetry (`lockdownd` / `usbmuxd` / `libimobiledevice`) uses undocumented proprietary protocols forbidden by PhoneProof policy. |
| **iOS (iPhone) → Android** | **NO (`UNAVAILABLE`)** | **NO (`UNAVAILABLE`)** | **NO (`UNAVAILABLE`)** | **YES** (all manual/reference checks; `dev_usb_descriptor` & `con_usb_link` marked `UNAVAILABLE`) | SwiftUI / UIKit / Camera / `PDFKit` / `CoreImage` / `CryptoKit` | iPhone provides **no generic USB Host API** to third-party apps. `ExternalAccessory` requires MFi hardware (ordinary Android phones are not MFi). `USBDriverKit` is unavailable on iPhone (restricted to M-series USB-C iPadOS/macOS with Apple-approved VID entitlements). |
| **iOS (iPhone) → iPhone** | **NO (`UNAVAILABLE`)** | **NO (`UNAVAILABLE`)** | **NO (`UNAVAILABLE`)** | **YES** (all manual/reference checks; `dev_usb_descriptor` & `con_usb_link` marked `UNAVAILABLE`) | SwiftUI / UIKit / Camera / `PDFKit` / `CoreImage` / `CryptoKit` | Same iPhone USB Host restriction **plus** prohibition on undocumented Apple `lockdownd`/`usbmuxd` protocols. |

### Notes on Non-Phone Apple Form Factors & Future Optional Transports
- **iPadOS (M-series, USB-C):** `USBDriverKit` exists on M-series USB-C iPads, **but** requires restricted Apple-approved entitlements per Vendor ID (often declined or delayed months). Therefore, PhoneProof treats iOS/iPadOS USB ADB as **`UNAVAILABLE`** in the baseline architecture and will only revisit if Apple grants documented entitlements.
- **Android 11+ Wireless Debugging (LAN):** An optional *future* non-USB transport could pair with an Android 11+ target over local Wi-Fi using explicit owner pairing codes (TLS + SPAKE2). This is **excluded** from the USB milestone and from iOS MVP to avoid unaudited third-party crypto dependencies and keep core workflows strictly offline/cable-based.
- **Self-inspection (app on target):** Explicitly **out of scope** for controller-to-target inspections because PhoneProof must never *require* installing a companion app on the inspected phone.

---

## 2. Diagnostic Category Capability Matrix (All 10 Categories)

Legend:
- `AUTO-ADB`: Automated read-only collection over authorized USB ADB (Android→Android Phase 3–4 only).
- `USB-DESC`: USB descriptor inspection only (`UsbManager`).
- `VISUAL-REF`: Controller displays reference guidance; technician judges the target screen.
- `MANUAL`: Guided technician interaction & confirmation on the target phone.
- `UNAVAIL`: Cannot be executed automatically; report explicitly shows `UNAVAILABLE` with reason (or switch to `MANUAL` where catalog allows).

| Category | Android → Android (ADB Authorized) | Android → Android (ADB Off / MTP) | Android → iPhone | iOS → Android | iOS → iPhone |
| --- | --- | --- | --- | --- | --- |
| **DEVICE** | `USB-DESC` + `AUTO-ADB` (model, OS, build, patch, CPU, RAM, `/data`) | `USB-DESC` only; OS fields `UNAVAIL` | `USB-DESC` (VID `0x05AC`/PTP hint only); OS fields `UNAVAIL` | `UNAVAIL` (or manual entry labeled `GUIDED_MANUAL`) | `UNAVAIL` (or manual entry labeled `GUIDED_MANUAL`) |
| **BATTERY** | `AUTO-ADB` (`dumpsys battery`: level, voltage, temp, charging, coarse health) + `MANUAL` obs | `MANUAL` obs only; telemetry `UNAVAIL` | `MANUAL` obs only; telemetry `UNAVAIL` | `MANUAL` obs only; telemetry `UNAVAIL` | `MANUAL` obs only; telemetry `UNAVAIL` |
| **DISPLAY** | `AUTO-ADB` (logical `wm size`/`wm density` only) + `VISUAL-REF` / `MANUAL` | `VISUAL-REF` / `MANUAL` | `VISUAL-REF` / `MANUAL` | `VISUAL-REF` / `MANUAL` | `VISUAL-REF` / `MANUAL` |
| **TOUCHSCREEN** | `MANUAL` | `MANUAL` | `MANUAL` | `MANUAL` | `MANUAL` |
| **AUDIO** | `MANUAL` | `MANUAL` | `MANUAL` | `MANUAL` | `MANUAL` |
| **CAMERA** | `MANUAL` (+ controller photo evidence) | `MANUAL` (+ controller photo evidence) | `MANUAL` (+ controller photo evidence) | `MANUAL` (+ controller photo evidence) | `MANUAL` (+ controller photo evidence) |
| **SENSORS** | `AUTO-ADB` (inventory only when exposed) + `MANUAL` | `MANUAL` | `MANUAL` | `MANUAL` | `MANUAL` |
| **CONNECTIVITY** | `USB-DESC` + `AUTO-ADB` (Wi-Fi/BT service state) + `MANUAL` (SIM/GPS) | `USB-DESC` + `MANUAL` | `USB-DESC` (PTP/VID only) + `MANUAL` | `MANUAL` (`USB-DESC` `UNAVAIL`) | `MANUAL` (`USB-DESC` `UNAVAIL`) |
| **PHYSICAL** | `MANUAL` | `MANUAL` | `MANUAL` | `MANUAL` | `MANUAL` |
| **FUNCTIONAL** | `MANUAL` | `MANUAL` | `MANUAL` | `MANUAL` | `MANUAL` |

---

## 3. Canonical 29-Test Capability Matrix

Matches `core-model/.../DiagnosticTestCatalog.java` and `docs/contracts/v1.0.0/test-catalog-v1.json` 1:1.

| Test ID | Category | Android → Android (ADB On) | Android → Android (ADB Off) | Android → iPhone | iOS → Android | iOS → iPhone |
| --- | --- | --- | --- | --- | --- | --- |
| `dev_usb_descriptor` | DEVICE | `USB_DESCRIPTOR` | `USB_DESCRIPTOR` | `USB_DESCRIPTOR` (VID/PTP only) | `UNAVAILABLE` | `UNAVAILABLE` |
| `dev_identification` | DEVICE | `AUTOMATED_ADB` | `UNAVAILABLE` | `UNAVAILABLE` | `UNAVAILABLE` | `UNAVAILABLE` |
| `dev_android_build` | DEVICE | `AUTOMATED_ADB` | `UNAVAILABLE` | `UNAVAILABLE` | `UNAVAILABLE` | `UNAVAILABLE` |
| `dev_cpu_info` | DEVICE | `AUTOMATED_ADB` | `UNAVAILABLE` | `UNAVAILABLE` | `UNAVAILABLE` | `UNAVAILABLE` |
| `dev_ram_info` | DEVICE | `AUTOMATED_ADB` | `UNAVAILABLE` | `UNAVAILABLE` | `UNAVAILABLE` | `UNAVAILABLE` |
| `dev_storage_info` | DEVICE | `AUTOMATED_ADB` | `UNAVAILABLE` | `UNAVAILABLE` | `UNAVAILABLE` | `UNAVAILABLE` |
| `bat_telemetry` | BATTERY | `AUTOMATED_ADB` | `UNAVAILABLE` | `UNAVAILABLE` | `UNAVAILABLE` | `UNAVAILABLE` |
| `bat_health_state` | BATTERY | `AUTOMATED_ADB` (coarse) | `UNAVAILABLE` | `UNAVAILABLE` | `UNAVAILABLE` | `UNAVAILABLE` |
| `bat_charging_obs` | BATTERY | `GUIDED_MANUAL` | `GUIDED_MANUAL` | `GUIDED_MANUAL` | `GUIDED_MANUAL` | `GUIDED_MANUAL` |
| `dsp_uniformity` | DISPLAY | `VISUAL_REFERENCE` | `VISUAL_REFERENCE` | `VISUAL_REFERENCE` | `VISUAL_REFERENCE` | `VISUAL_REFERENCE` |
| `dsp_burn_in` | DISPLAY | `GUIDED_MANUAL` | `GUIDED_MANUAL` | `GUIDED_MANUAL` | `GUIDED_MANUAL` | `GUIDED_MANUAL` |
| `dsp_brightness` | DISPLAY | `GUIDED_MANUAL` | `GUIDED_MANUAL` | `GUIDED_MANUAL` | `GUIDED_MANUAL` | `GUIDED_MANUAL` |
| `tch_zones` | TOUCHSCREEN | `GUIDED_MANUAL` | `GUIDED_MANUAL` | `GUIDED_MANUAL` | `GUIDED_MANUAL` | `GUIDED_MANUAL` |
| `tch_multitouch` | TOUCHSCREEN | `GUIDED_MANUAL` | `GUIDED_MANUAL` | `GUIDED_MANUAL` | `GUIDED_MANUAL` | `GUIDED_MANUAL` |
| `aud_speaker` | AUDIO | `GUIDED_MANUAL` | `GUIDED_MANUAL` | `GUIDED_MANUAL` | `GUIDED_MANUAL` | `GUIDED_MANUAL` |
| `aud_microphone` | AUDIO | `GUIDED_MANUAL` | `GUIDED_MANUAL` | `GUIDED_MANUAL` | `GUIDED_MANUAL` | `GUIDED_MANUAL` |
| `cam_rear` | CAMERA | `GUIDED_MANUAL` | `GUIDED_MANUAL` | `GUIDED_MANUAL` | `GUIDED_MANUAL` | `GUIDED_MANUAL` |
| `cam_front_video` | CAMERA | `GUIDED_MANUAL` | `GUIDED_MANUAL` | `GUIDED_MANUAL` | `GUIDED_MANUAL` | `GUIDED_MANUAL` |
| `sns_adb_inventory` | SENSORS | `AUTOMATED_ADB` | `UNAVAILABLE` | `UNAVAILABLE` | `UNAVAILABLE` | `UNAVAILABLE` |
| `sns_rotation_proximity` | SENSORS | `GUIDED_MANUAL` | `GUIDED_MANUAL` | `GUIDED_MANUAL` | `GUIDED_MANUAL` | `GUIDED_MANUAL` |
| `con_usb_link` | CONNECTIVITY | `USB_DESCRIPTOR` | `USB_DESCRIPTOR` (`WARNING`) | `USB_DESCRIPTOR` (`WARNING`: no ADB) | `UNAVAILABLE` | `UNAVAILABLE` |
| `con_wifi_bt` | CONNECTIVITY | `AUTOMATED_ADB` | `UNAVAILABLE` | `UNAVAILABLE` | `UNAVAILABLE` | `UNAVAILABLE` |
| `con_network_sim_gps` | CONNECTIVITY | `GUIDED_MANUAL` | `GUIDED_MANUAL` | `GUIDED_MANUAL` | `GUIDED_MANUAL` | `GUIDED_MANUAL` |
| `phy_glass_frame` | PHYSICAL | `GUIDED_MANUAL` | `GUIDED_MANUAL` | `GUIDED_MANUAL` | `GUIDED_MANUAL` | `GUIDED_MANUAL` |
| `phy_ports_lenses_tray` | PHYSICAL | `GUIDED_MANUAL` | `GUIDED_MANUAL` | `GUIDED_MANUAL` | `GUIDED_MANUAL` | `GUIDED_MANUAL` |
| `phy_opening_liquid` | PHYSICAL | `GUIDED_MANUAL` | `GUIDED_MANUAL` | `GUIDED_MANUAL` | `GUIDED_MANUAL` | `GUIDED_MANUAL` |
| `fnc_buttons_vibe` | FUNCTIONAL | `GUIDED_MANUAL` | `GUIDED_MANUAL` | `GUIDED_MANUAL` | `GUIDED_MANUAL` | `GUIDED_MANUAL` |
| `fnc_biometrics` | FUNCTIONAL | `GUIDED_MANUAL` | `GUIDED_MANUAL` | `GUIDED_MANUAL` | `GUIDED_MANUAL` | `GUIDED_MANUAL` |
| `fnc_nfc_wireless` | FUNCTIONAL | `GUIDED_MANUAL` | `GUIDED_MANUAL` | `GUIDED_MANUAL` | `GUIDED_MANUAL` | `GUIDED_MANUAL` |

*Note:* Even when a test has `AUTOMATED_ADB` unavailable, a technician may optionally record a manual observation for model/OS/storage read visually from the target phone's Settings app — in that case, `testMethod` **must** be recorded as `GUIDED_MANUAL`, never `AUTOMATED_ADB`.

---

## 4. Known Hardware, OS & Manufacturer Limitations

| Platform | Limitation | How PhoneProof Handles It Honestly |
| --- | --- | --- |
| **Android 10+ (Target)** | IMEI, MEID, and hardware serial restricted from normal USB/shell access or privacy-sensitive. | Treated as optional `RESTRICTED` metadata; never primary keys; never extracted silently. |
| **Android OEMs (Samsung/Xiaomi/Oppo/Vivo)** | Some OEMs require extra toggles (e.g., USB debugging security settings) or show different `dumpsys` output formats and battery health units. | Parsers handle missing/unexpected keys gracefully and mark individual fields `UNAVAILABLE` instead of guessing or crashing. |
| **iOS Target (USB Restricted Mode)** | iPhones locked >1 hour disable USB data until unlocked by the owner. | Clearly instruct the owner to unlock; even after unlocking, no undocumented Apple protocols are invoked. |
| **USB-C Cables & OTG** | Charging-only cables lack data wires; USB-C↔C connections can negotiate the target phone as host. | `UsbConnectionEngine` reports `CHARGING_ONLY_OR_NON_DATA` with troubleshooting steps; never marks link as passed. |
| **Battery Health / Capacity** | `dumpsys battery` rarely exposes chemical cycle count or true mAh capacity on stock Android. | Never computes fabricated percentage health; displays only OS-reported fields with explicit caveats. |
