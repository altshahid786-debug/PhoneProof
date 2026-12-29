# Phase 2 Physical Device QA Checklist

Complete this checklist on real physical Android hardware **before** beginning Phase 3 (ADB Host Engine).

## Controller Compatibility
- [ ] Controller phone with USB-C Host/OTG support (verify `USB Host Status` card shows supported).
- [ ] Controller phone/tablet without USB Host support (if available) — confirms app installs cleanly, reports `USB_HOST_UNSUPPORTED`, and allows Guided Manual Inspection without crashing.
- [ ] Controller running Android 12, 13, 14, and 15/16 — verifies `FLAG_MUTABLE` explicit `PendingIntent` and `RECEIVER_NOT_EXPORTED` receiver do not throw `IllegalArgumentException` or `SecurityException`.

## Cables & Adapters
- [ ] Known-good USB-C to USB-C data cable.
- [ ] USB-A OTG adapter + USB-A to USB-C data cable.
- [ ] Charging-only cable — confirms `NO DATA DEVICE` / `CHARGING_ONLY_OR_NON_DATA` warning (no crash, no false pass).
- [ ] Passive USB hub — confirms hub is classified as `USB Hub` and instructs direct connection.
- [ ] Non-phone peripheral (e.g., USB keyboard/mouse or flash drive) — confirms `Non-phone USB peripheral` classification.

## Target Phone Scenarios (Test across >= 2 OEMs, e.g., Pixel, Samsung, Xiaomi, OnePlus)
- [ ] Target phone with USB debugging **OFF** (Charging only) — confirms honest no-interface/no-ADB result.
- [ ] Target phone with USB debugging **OFF** (File Transfer / MTP) — confirms MTP detected, `NO ADB`, link to ADB Guidance shown.
- [ ] Target phone with USB debugging **ON** — confirms `ADB READY` badge (`0xFF/0x42/0x01` with bulk IN + OUT endpoints).
- [ ] USB permission prompt **Denied** — confirms `PERMISSION_DENIED` state, no crash, retry button works.
- [ ] USB permission prompt **Granted** — confirms `Verify ADB Interface Claim` succeeds and prints claimed interface ID.
- [ ] **Mid-session disconnect:** Unplug cable while interface is claimed — confirms safe cleanup, no ANR/crash, and saved session records remain intact in Room DB.
- [ ] **Reconnect:** Re-plug cable — confirms re-enumeration and clean recovery.
- [ ] **Insufficient power / role reversal:** Test with target phone <20% battery or reversed USB-C direction; confirm meaningful error messaging.

## Offline & Persistence Verification
- [ ] Enable Airplane Mode on controller phone — confirm all Phase 1 & 2 workflows operate offline.
- [ ] Create session with consent gate ON — verify unchecked consent blocks session creation.
- [ ] Save USB descriptor snapshot to session, record a manual observation (`PASS`/`FAIL`/`WARNING`), force-close and relaunch PhoneProof — confirm Room DB preserves all data and audit trail.
- [ ] Search and status filter chips in History return expected persisted sessions.
