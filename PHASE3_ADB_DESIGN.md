# Phase 3 Design: `:core-adb` USB-Bulk ADB Host Engine (Android)

> **Status:** `DESIGN PROPOSAL — NO SOURCE CODE WRITTEN YET`  
> **Depends on:** Approval of [ARCHITECTURE.md](ARCHITECTURE.md) & [COMPATIBILITY_MATRIX.md](COMPATIBILITY_MATRIX.md).  
> **Language & Dependencies:** Pure Java 17 codec + Android SDK (`UsbDeviceConnection`, `AndroidKeyStore`, `javax.crypto`) — **zero new third-party runtime dependencies**.

---

## 1. Goals & Non-Goals

**Goals**
1. Implement a minimal, auditable, read-only AOSP ADB Host protocol engine directly over Phase 2's claimed `UsbDeviceConnection` bulk IN/OUT endpoints.
2. Perform standard Android ADB RSA-2048 challenge-response authentication (`CNXN` → `AUTH(TOKEN)` → `AUTH(SIGNATURE)` → optional `AUTH(RSAPUBLICKEY)` triggering the target phone's normal **"Allow USB debugging?"** prompt).
3. Enforce `AdbCommandAllowlist.requireAllowed(command)` at the lowest execution boundary so no arbitrary shell command can ever leave the controller.
4. Handle timeouts, user rejection, mid-transfer USB disconnects, oversized payloads, and malformed packets without crashing or leaking open USB handles.

**Non-Goals**
- No `STLS` / Wireless Debugging TLS pairing (not used on USB bulk transport).
- No `sync:` file transfer, `install:`, `reboot:`, `push`, `pull`, `backup`, or interactive shell terminal.
- No bypass of USB debugging or RSA authorization prompts.

---

## 2. Module Layout (`:core-adb`)

```
core-adb/
├── build.gradle                         (Android library, minSdk 26, compileSdk 35, Java 17)
├── src/main/java/com/phoneproof/core/adb/
│   ├── protocol/                        (Pure Java — 100% JVM unit-testable)
│   │   ├── AdbConstants.java            (A_CNXN, A_AUTH, A_OPEN, A_OKAY, A_WRTE, A_CLSE, A_VERSION, maxdata)
│   │   ├── AdbMessage.java              (24-byte LE header + payload + magic/checksum codecs)
│   │   ├── AdbPublicKeyEncoder.java     (524-byte AOSP RSAPublicKey binary struct + Base64 " user@host\0")
│   │   ├── AdbTransport.java            (Interface: read(len, timeoutMs), write(bytes, timeoutMs), close())
│   │   └── AdbProtocolSession.java      (CNXN/AUTH handshake, OPEN/OKAY/WRTE/CLSE single-stream command runner)
│   ├── crypto/                          (Android Keystore-backed key persistence)
│   │   └── AdbKeyManager.java           (Generates RSA-2048 keypair once; encrypts PKCS#8 private key at rest
│   │                                     with AES-256-GCM master key in AndroidKeyStore; exports SHA-256 fingerprint)
│   ├── transport/
│   │   └── UsbBulkAdbTransport.java     (Implements AdbTransport via UsbDeviceConnection.bulkTransfer())
│   ├── model/
│   │   ├── AdbSessionState.java         (DISCONNECTED, CONNECTING, AUTH_SIGNING, AWAITING_OWNER_APPROVAL,
│   │   │                                 AUTHORIZED, AUTH_REJECTED, TIMEOUT, DISCONNECTED_ERROR)
│   │   ├── AdbCommandResult.java        (operation, stdout, truncated, durationMs, error)
│   │   └── AdbException.java            (typed protocol/timeout/security/IO exceptions)
│   └── AdbHostController.java           (Single-executor façade exposing LiveData<AdbSessionState> +
│                                         executeAllowlisted(AdbCommandAllowlist.Operation))
└── src/test/java/com/phoneproof/core/adb/
    ├── AdbMessageTest.java              (24-byte LE framing, magic XOR, checksum, bad magic, maxdata cap)
    ├── AdbPublicKeyEncoderTest.java     (524-byte struct size, n0inv, Montgomery rr, terminator)
    └── AdbProtocolSessionTest.java      (Fake AdbTransport: known-key CNXN, new-key RSA prompt, reject,
                                          chunked WRTE, CLSE, timeout, allowlist block, disconnect mid-read)
```

*Note on `:core-usb` integration:* Phase 2's `UsbConnectionEngine` currently owns the `UsbDeviceConnection` and `UsbInterface`. We will add **one small, non-breaking accessor** (or handoff method) so `UsbBulkAdbTransport` borrows the claimed connection and bulk IN/OUT `UsbEndpoint`s cleanly without altering existing Phase 2 UI flows.

---

## 3. AOSP ADB Wire Protocol Details

### 3.1 24-Byte Message Header (Little-Endian)
| Offset | Size | Field | Notes |
| --- | --- | --- | --- |
| `0` | 4 | `command` | ASCII little-endian int: `CNXN` (`0x4E584E43`), `AUTH` (`0x48545541`), `OPEN` (`0x4E45504F`), `OKAY` (`0x59414B4F`), `WRTE` (`0x45545257`), `CLSE` (`0x45534C43`). |
| `4` | 4 | `arg0` | Command-specific (e.g., `A_VERSION`, `AUTH_TYPE_*`, `localId`). |
| `8` | 4 | `arg1` | Command-specific (e.g., `maxdata`, `remoteId`). |
| `12` | 4 | `data_length` | Payload length in bytes (`0 <= data_length <= maxdata`). Reject negative or oversized values immediately to prevent OOM. |
| `16` | 4 | `data_crc32` | Unsigned byte sum (legacy pre-`0x01000001` versions); skipped in `0x01000001` (`A_VERSION_SKIP_CHECKSUM`), still computed safely when talking to older `adbd` (`0x01000000`). |
| `20` | 4 | `magic` | `command ^ 0xFFFFFFFF`. Validate on every received packet. |

### 3.2 Handshake & RSA Authentication Flow
1. Controller sends `CNXN(version=0x01000001, maxdata=262144, payload="host::features=shell_v2,cmd\0")` *(note: cap initial outgoing `maxdata` conservatively at `4096` until target replies, per AOSP `protocol.txt`! Wait: actually send `maxdata=256*1024` as supported receive buffer, while honoring target's returned `maxdata` for all writes and never exceeding `4096` on initial `AUTH` packets).*
2. Target replies `AUTH(type=1 [TOKEN], 20-byte random token)`.
3. Controller signs the token with RSA-2048 (`SHA-1` DigestInfo padding as required by AOSP `adbd` `RSAPublicKey` verification — **documenting clearly** that this SHA-1 PKCS#1 v1.5 format is mandated by AOSP's `adbd` USB protocol, NOT chosen for PhoneProof's own report signing, which uses ECDSA-P256-SHA256!). Sends `AUTH(type=2 [SIGNATURE], sig)`.
4. If target already trusts the key → target replies `CNXN(remoteVersion, remoteMaxData, deviceBanner)` → state = `AUTHORIZED`.
5. If target replies with another `AUTH(TOKEN)` → controller sends **once** `AUTH(type=3 [RSAPUBLICKEY], base64PubKey + " phoneproof@android\0")`, transitions UI to `AWAITING_OWNER_APPROVAL`, and waits up to 45 seconds for the owner to accept or reject the prompt on the inspected phone.
6. If rejected or timed out → clean close, zero retry loops, clear user-facing error state (`AUTH_REJECTED` / `TIMEOUT`).

### 3.3 Read-Only Command Execution
1. Caller passes an enum value `AdbCommandAllowlist.Operation` (never an arbitrary string).
2. Double-check `AdbCommandAllowlist.requireAllowed(op.getCommand())`.
3. Allocate non-zero `localId`, send `OPEN(localId, 0, "shell:" + command + "\0")`.
   *(Use plain `shell:` for broadest Android 5–16 compatibility; cap captured stdout at `512 KiB` per command with `truncated=true` flag so huge `dumpsys` output cannot exhaust controller RAM.)*
4. Loop reading packets with per-read timeout (`5s` command / `45s` awaiting owner RSA tap):
   - `OKAY(remoteId, localId)`: record `remoteId`.
   - `WRTE(remoteId, localId, data)`: append to bounded UTF-8 buffer, immediately send `OKAY(localId, remoteId)` ack (respecting ADB flow control).
   - `CLSE(remoteId, localId)`: send `CLSE(localId, remoteId)` and return `AdbCommandResult`.
5. On `IOException` / `bulkTransfer < 0` / device detach: close stream cleanly, emit `DISCONNECTED_ERROR`, preserve all previously persisted Room results.

---

## 4. Key Management Security (`AdbKeyManager`)

- **Never** store an unencrypted RSA private key on disk or in `SharedPreferences`!
- Generate an AES-256-GCM wrapping key inside `AndroidKeyStore` (`PURPOSE_ENCRYPT | PURPOSE_DECRYPT`, non-exportable).
- Generate the RSA-2048 ADB keypair via `KeyPairGenerator.getInstance("RSA")` *(software keypair is needed because AOSP `adbd` requires raw PKCS#1 v1.5 signing of a pre-computed 20-byte SHA-1 token without double-hashing, which `AndroidKeyStore` cannot always expose across API 26–35 via `NONEwithRSA` consistently; encrypting the PKCS#8 private key bytes with an `AndroidKeyStore` AES-256-GCM key provides strong hardware-backed at-rest protection while staying 100% compatible across Android versions!)*
- Store only `iv + ciphertext` in `noBackupFilesDir/adb_key.enc` and expose a formatted SHA-256 fingerprint in the UI so technicians/owners can match the prompt.

---

## 5. Implementation Milestones (Once Approved)

1. **Step 3A:** Create `:core-adb` pure-Java `protocol/` classes + comprehensive unit tests using a fake in-memory `AdbTransport`. Verify 100% pass locally via Gradle.
2. **Step 3B:** Add `AdbKeyManager` + `UsbBulkAdbTransport` + minimal `:core-usb` connection handoff accessor + `AdbHostController`.
3. **Step 3C:** Wire `AdbGuidanceFragment` / `UsbConnectionFragment` with live `Connect ADB (Authorized)`, `Awaiting Owner Prompt`, RSA fingerprint display, and read-only smoke test button (`getprop ro.product.manufacturer` / `model` / `release`).
4. **Step 3D:** Validate on real physical hardware across multiple Android versions/OEMs and update `PHYSICAL_DEVICE_QA_CHECKLIST.md`.
5. **Only after 3A–3D stabilize:** Add v1.0.0 JSON export/import in `:core-model`/`:core-database`, then proceed to Phase 4 parsers and Phase 5–7.
