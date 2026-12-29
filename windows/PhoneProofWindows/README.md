# PhoneProof Windows Desktop (`v1.2.0-windows`)

Offline-first Windows desktop companion workbench for **PhoneProof**, connected to both **PhoneProof Android Controller** and **PhoneProof Agent APK** over local Wi-Fi/Hotspot using the shared `v1.0.0` `InspectionBundle` JSON contract.

## Honest Capability Matrix (Windows PC)

| Check | What Windows PC CAN Do | Real-World Limitation (Cannot Detect) |
| --- | --- | --- |
| **iPhone Identity & Lock State** | `lockdownd` Model, Region, iOS/Build, ActivationState, Supervision (`Trust This Computer`, zero jailbreak) | Cannot bypass Activation Lock / Find My or query Apple private GSX servers offline |
| **iPhone Real Battery Diagnostics** | `IORegistry` Cycle Count, Design Capacity (`mAh`), Nominal/Max Capacity (`mAh`), Voltage, Temp, BatSN (where exposed) | A pristine replacement cell welded onto an original BMS board + reset chip can spoof CycleCount/SOH |
| **iPhone `panic-full` / `ResetCounter` Logs** | Auto-pulls `.ips` crash/panic logs over USB into a temp folder & parses hardware-flex / BMS / NAND / Face ID clues | If logs were cleared by a factory reset or never occurred during testing, history won't show |
| **Android USB (if Debugging ON)** | Read-only `adb` allowlist (`getprop`, `ro.boot.flash.locked`, `ro.boot.verifiedbootstate`, Knox `warranty_bit`, `dumpsys battery`, RAM/storage/sensors/radios) | Cannot read internal hardware serials when Developer Mode is OFF (use `PhoneProof Agent` instead) |
| **Android Fastboot (optional)** | Read-only `fastboot getvar all` filtered to safe non-PII bootloader variables | Only when seller manually boots bootloader mode |
| **Display IC Transfer / Micro-Soldering** | `#000000` LCD-glow checks, chin/corner/tilt checklist, Apple **Parts & Service History** tracking | **No software anywhere can definitively prove or disprove a skilled display IC transfer** |

## Windows Setup (No Jailbreak, Zero Cloud)

### Option A — Run the Prebuilt Executable
Download `PhoneProof-Windows.exe` from the **GitHub Actions** artifact (`phoneproof-windows-exe`) or release page and launch it directly.

### Option B — Run From Source (Python 3.10+)
```powershell
cd windows\PhoneProofWindows
python -m phoneproof_win
```

### Optional USB Drivers & CLI Tools
PhoneProof Windows invokes external CLI tools strictly as decoupled subprocesses (no GPL libraries are bundled inside this repo):

1. **For iPhone USB Deep Check:**
   - Install **Apple Devices** (Microsoft Store) or **iTunes** so Windows gets the `Apple Mobile Device Service` (`usbmuxd`) USB driver.
   - Install [`pymobiledevice3`](https://github.com/doronz88/pymobiledevice3) (GPL-3.0, actively maintained):
     ```powershell
     powershell -ExecutionPolicy ByPass -c "irm https://astral.sh/uv/install.ps1 | iex"
     uv tool install --managed-python pymobiledevice3
     ```
     *(Alternative: place `libimobiledevice` binaries — `idevice_id`, `ideviceinfo`, `idevicediagnostics`, `idevicecrashreport` — on `PATH`.)*
   - Unlock the iPhone, connect a data cable, and tap **Trust This Computer**.

2. **For Android USB ADB / Fastboot (optional):**
   - Extract [Google Android SDK Platform Tools](https://developer.android.com/tools/releases/platform-tools) and add the folder to `PATH`.
   - **Want zero Developer Mode (keeps UPI/banking apps working)?** Skip ADB and use **Tab 5 (Connected Android ↔ PC)** with `PhoneProof Agent APK`!

## Connecting PhoneProof Windows ↔ Android
1. Open **Tab 5: Connected Android ↔ PC** and click **Start Sync Bridge**.
2. Copy the local URL (`http://<pc-ip>:8766/t/<token>`):
   - Paste it into **PhoneProof Agent APK** on any target Android phone → live hardware, touch, audio, mic, and **3-min battery stress test** go straight into Windows SQLite!
   - Paste it into **PhoneProof Android Controller → Windows PC Sync** → **Push** active Android sessions to PC or **Pull** Windows iPhone/Android scan sessions directly into Android Room!

## Run Unit Tests
```bash
python3 -m unittest discover -s windows/PhoneProofWindows/tests -v
```
