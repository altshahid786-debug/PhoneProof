"""Dark-first desktop GUI for PhoneProof Windows using built-in tkinter/ttk (zero pip GUI deps)."""

from __future__ import annotations

import json
import pathlib
import platform
import threading
import tkinter as tk
import webbrowser
from datetime import datetime
from tkinter import filedialog, messagebox, scrolledtext, ttk

from . import APP_VERSION
from .analyzers import (
    IntakeInput,
    analyze_panic_log,
    evaluate_age_vs_cycles,
    evaluate_anti_tamper,
)
from .android_adapter import AndroidScanResult, detect_and_scan_android
from .database import InspectionStore
from .iphone_adapter import IphoneScanResult, detect_and_scan_iphone
from .models import InspectionBundle, TestMethod, TestStatus
from .report_html import save_html_report
from .sync_server import LocalBridgeServer

BG = "#0B0F17"
SURFACE = "#121826"
ELEVATED = "#192234"
BORDER = "#25324A"
PRIMARY = "#2DD4BF"
TEXT = "#F1F5F9"
MUTED = "#94A3B8"
WARN = "#F59E0B"
FAIL = "#EF4444"
PASS = "#22C55E"


def _fmt_ms(ms: int) -> str:
    try:
        return datetime.fromtimestamp(ms / 1000.0).strftime("%Y-%m-%d %H:%M")
    except (OSError, ValueError):
        return "-"


class PhoneProofWindowsApp:
    def __init__(self, root: tk.Tk) -> None:
        self.root = root
        self.root.title(f"PhoneProof Windows ({APP_VERSION}) — Offline Mobile Shop Workbench")
        self.root.geometry("1120x740")
        self.root.minsize(920, 620)
        self.root.configure(bg=BG)

        self.store = InspectionStore()
        self.bridge = LocalBridgeServer(self.store, port=8766, on_event=self._log_bridge_event_threadsafe)
        self.last_iphone: IphoneScanResult | None = None
        self.last_android: AndroidScanResult | None = None
        self.last_panic_alert = False
        self.last_cycle_risk = "INCONCLUSIVE"
        self.os_label = f"Windows {platform.release()}" if platform.system() == "Windows" else platform.platform()

        self._configure_styles()
        self._build_header()
        self._build_tabs()
        self._refresh_history()
        self.root.protocol("WM_DELETE_WINDOW", self._on_close)

    def _configure_styles(self) -> None:
        style = ttk.Style(self.root)
        try:
            style.theme_use("clam")
        except tk.TclError:
            pass
        style.configure(".", background=BG, foreground=TEXT, fieldbackground=ELEVATED, font=("Segoe UI", 10))
        style.configure("TFrame", background=BG)
        style.configure("Card.TFrame", background=SURFACE, relief="solid", borderwidth=1)
        style.configure("TLabel", background=BG, foreground=TEXT)
        style.configure("Card.TLabel", background=SURFACE, foreground=TEXT)
        style.configure("Muted.TLabel", background=SURFACE, foreground=MUTED, font=("Segoe UI", 9))
        style.configure("Warn.TLabel", background=SURFACE, foreground=WARN, font=("Segoe UI", 9, "bold"))
        style.configure("Heading.TLabel", background=BG, foreground=PRIMARY, font=("Segoe UI", 14, "bold"))
        style.configure("Subhead.TLabel", background=SURFACE, foreground=PRIMARY, font=("Segoe UI", 11, "bold"))
        style.configure("TNotebook", background=BG, borderwidth=0)
        style.configure("TNotebook.Tab", background=SURFACE, foreground=MUTED, padding=(14, 8), font=("Segoe UI", 10, "bold"))
        style.map("TNotebook.Tab", background=[("selected", ELEVATED)], foreground=[("selected", PRIMARY)])
        style.configure("Primary.TButton", background=PRIMARY, foreground="#042F2E", font=("Segoe UI", 10, "bold"), padding=(12, 6))
        style.map("Primary.TButton", background=[("active", "#5EEAD4")])
        style.configure("TButton", background=ELEVATED, foreground=TEXT, padding=(10, 6))
        style.configure("TCheckbutton", background=SURFACE, foreground=TEXT)
        style.configure("Treeview", background=SURFACE, fieldbackground=SURFACE, foreground=TEXT, rowheight=26)
        style.configure("Treeview.Heading", background=ELEVATED, foreground=PRIMARY, font=("Segoe UI", 9, "bold"))

    def _build_header(self) -> None:
        bar = tk.Frame(self.root, bg=SURFACE, highlightthickness=1, highlightbackground=BORDER)
        bar.pack(fill="x", padx=12, pady=(10, 6))
        left = tk.Frame(bar, bg=SURFACE)
        left.pack(side="left", padx=14, pady=10)
        tk.Label(left, text="PHONEPROOF WINDOWS", bg=SURFACE, fg=PRIMARY, font=("Segoe UI", 15, "bold")).pack(anchor="w")
        tk.Label(
            left,
            text="Offline iPhone & Android Shop Diagnostics · Zero Jailbreak · Connected to PhoneProof Android & Agent",
            bg=SURFACE,
            fg=MUTED,
            font=("Segoe UI", 9),
        ).pack(anchor="w")
        self.lbl_status = tk.Label(bar, text="Ready", bg=ELEVATED, fg=PRIMARY, padx=12, pady=6, font=("Segoe UI", 9, "bold"))
        self.lbl_status.pack(side="right", padx=14, pady=10)

    def _build_tabs(self) -> None:
        nb = ttk.Notebook(self.root)
        nb.pack(fill="both", expand=True, padx=12, pady=(0, 12))

        self.tab_overview = ttk.Frame(nb)
        self.tab_iphone = ttk.Frame(nb)
        self.tab_android = ttk.Frame(nb)
        self.tab_antifraud = ttk.Frame(nb)
        self.tab_sync = ttk.Frame(nb)
        self.tab_history = ttk.Frame(nb)

        nb.add(self.tab_overview, text="1. Overview & Scan")
        nb.add(self.tab_iphone, text="2. iPhone USB Deep Check")
        nb.add(self.tab_android, text="3. Android USB / Fastboot")
        nb.add(self.tab_antifraud, text="4. Anti-Fraud & IC-Swap")
        nb.add(self.tab_sync, text="5. Connected Android ↔ PC")
        nb.add(self.tab_history, text="6. History & Report")

        self._build_overview_tab()
        self._build_iphone_tab()
        self._build_android_tab()
        self._build_antifraud_tab()
        self._build_sync_tab()
        self._build_history_tab()

    def _make_text(self, parent: tk.Widget, height: int = 12) -> scrolledtext.ScrolledText:
        txt = scrolledtext.ScrolledText(
            parent,
            height=height,
            bg=BG,
            fg=TEXT,
            insertbackground=PRIMARY,
            relief="flat",
            font=("Consolas", 10),
            wrap="word",
        )
        return txt

    def _set_text(self, widget: scrolledtext.ScrolledText, content: str) -> None:
        widget.configure(state="normal")
        widget.delete("1.0", "end")
        widget.insert("1.0", content)
        widget.configure(state="disabled")

    def _build_overview_tab(self) -> None:
        card = ttk.Frame(self.tab_overview, style="Card.TFrame", padding=16)
        card.pack(fill="x", padx=10, pady=10)
        ttk.Label(card, text="One-Tap USB Scan (iPhone + Android)", style="Subhead.TLabel").pack(anchor="w")
        ttk.Label(
            card,
            text=(
                "Honest Reality Check: A Windows PC can read MUCH deeper than Android-to-Android — "
                "including iPhone real Battery Cycle Count, Design vs Nominal mAh, Activation/Supervision, "
                "automatic USB panic-full/.ips crash logs, and Android bootloader/verified-boot state. "
                "HOWEVER, no software can definitively catch a skilled display IC transfer or a new cell "
                "spot-welded onto an original BMS board."
            ),
            style="Warn.TLabel",
            wraplength=980,
        ).pack(anchor="w", pady=(6, 10))
        btn_row = tk.Frame(card, bg=SURFACE)
        btn_row.pack(fill="x")
        ttk.Button(btn_row, text="Scan All Connected USB Devices", style="Primary.TButton", command=self._scan_all).pack(side="left", padx=(0, 8))
        ttk.Button(btn_row, text="Start / Copy Android↔PC Sync Bridge", command=self._toggle_bridge).pack(side="left")

        self.txt_overview = self._make_text(self.tab_overview, height=20)
        self.txt_overview.pack(fill="both", expand=True, padx=10, pady=(0, 10))
        self._set_text(
            self.txt_overview,
            "Click 'Scan All Connected USB Devices' to inspect connected iPhones and Android phones.\n\n"
            "Requirements:\n"
            "• iPhone (zero jailbreak, zero Dev Mode): Apple Devices (or iTunes) USB driver + pymobiledevice3 "
            "(`uv tool install pymobiledevice3`) OR libimobiledevice on PATH. Tap 'Trust This Computer'.\n"
            "• Android (zero Dev Mode, UPI-safe): Start Tab 5 Bridge Server and send results from PhoneProof Agent APK!\n"
            "• Android (optional USB ADB/Fastboot): Google Platform Tools (`adb` / `fastboot`) on PATH.\n",
        )

    def _build_iphone_tab(self) -> None:
        top = ttk.Frame(self.tab_iphone, style="Card.TFrame", padding=12)
        top.pack(fill="x", padx=10, pady=10)
        ttk.Label(top, text="iPhone USB Diagnostics (lockdownd + IORegistry Battery + Auto panic-full Pull)", style="Subhead.TLabel").pack(anchor="w")
        row = tk.Frame(top, bg=SURFACE)
        row.pack(fill="x", pady=(8, 0))
        ttk.Button(row, text="Scan Connected iPhone", style="Primary.TButton", command=self._scan_iphone_async).pack(side="left", padx=(0, 8))
        ttk.Button(row, text="Save iPhone Scan to History", command=self._save_iphone_session).pack(side="left")
        self.txt_iphone = self._make_text(self.tab_iphone, height=22)
        self.txt_iphone.pack(fill="both", expand=True, padx=10, pady=(0, 10))
        self._set_text(self.txt_iphone, "No iPhone scanned yet.")

    def _build_android_tab(self) -> None:
        top = ttk.Frame(self.tab_android, style="Card.TFrame", padding=12)
        top.pack(fill="x", padx=10, pady=10)
        ttk.Label(top, text="Android USB Diagnostics (Read-Only ADB Allowlist & Optional Fastboot getvar)", style="Subhead.TLabel").pack(anchor="w")
        row = tk.Frame(top, bg=SURFACE)
        row.pack(fill="x", pady=(8, 0))
        ttk.Button(row, text="Scan Android USB / Fastboot", style="Primary.TButton", command=self._scan_android_async).pack(side="left", padx=(0, 8))
        ttk.Button(row, text="Save Android Scan to History", command=self._save_android_session).pack(side="left")
        self.txt_android = self._make_text(self.tab_android, height=22)
        self.txt_android.pack(fill="both", expand=True, padx=10, pady=(0, 10))
        self._set_text(
            self.txt_android,
            "No Android scan yet.\nTip: For zero Developer Mode (keeps UPI/banking apps working), "
            "run PhoneProof Agent APK on the target phone and send results to Tab 5 (Connected Android ↔ PC).",
        )

    def _build_antifraud_tab(self) -> None:
        wrap = ttk.Frame(self.tab_antifraud, padding=10)
        wrap.pack(fill="both", expand=True)

        left = ttk.Frame(wrap, style="Card.TFrame", padding=12)
        left.pack(side="left", fill="y", padx=(0, 8))
        ttk.Label(left, text="IC-Swap & Physical Flags", style="Subhead.TLabel").pack(anchor="w", pady=(0, 6))

        self.var_oled = tk.BooleanVar()
        self.var_chin = tk.BooleanVar()
        self.var_tilt = tk.BooleanVar()
        self.var_tt = tk.BooleanVar()
        self.var_lock = tk.BooleanVar()
        self.var_screw = tk.BooleanVar()
        self.var_lci = tk.BooleanVar()
        self.var_dust = tk.BooleanVar()
        self.var_bl = tk.BooleanVar()

        for text, var in [
            ("OLED glows grey/blue on #000000 (LCD copy)", self.var_oled),
            ("Thick chin or mismatched rounded corners", self.var_chin),
            ("Poor tilt angle / weak max brightness", self.var_tilt),
            ("True Tone / auto-brightness missing", self.var_tt),
            ("Activation / Find My / Carrier / EMI Lock", self.var_lock),
            ("Screw marks / glue lift / frame gap", self.var_screw),
            ("Liquid Contact Indicator (LCI) triggered", self.var_lci),
            ("Dust/smudges inside camera lens", self.var_dust),
            ("Android Bootloader unlocked / non-green", self.var_bl),
        ]:
            ttk.Checkbutton(left, text=text, variable=var).pack(anchor="w", pady=2)

        ttk.Label(left, text="Apple Parts & Service History:", style="Muted.TLabel").pack(anchor="w", pady=(8, 2))
        self.var_apple_parts = tk.StringVar(value="NA")
        ttk.Combobox(
            left,
            textvariable=self.var_apple_parts,
            values=("NA", "NONE", "GENUINE", "USED", "UNKNOWN", "FINISH_REPAIR"),
            state="readonly",
            width=18,
        ).pack(anchor="w")

        ttk.Label(left, text="Age (mo) / Health % / Cycles:", style="Muted.TLabel").pack(anchor="w", pady=(8, 2))
        crow = tk.Frame(left, bg=SURFACE)
        crow.pack(anchor="w")
        self.ent_age = tk.Entry(crow, width=6, bg=ELEVATED, fg=TEXT, insertbackground=PRIMARY)
        self.ent_hp = tk.Entry(crow, width=6, bg=ELEVATED, fg=TEXT, insertbackground=PRIMARY)
        self.ent_cyc = tk.Entry(crow, width=7, bg=ELEVATED, fg=TEXT, insertbackground=PRIMARY)
        self.ent_age.pack(side="left", padx=(0, 4))
        self.ent_hp.pack(side="left", padx=(0, 4))
        self.ent_cyc.pack(side="left")

        ttk.Button(left, text="Evaluate Pre-Purchase Risk", style="Primary.TButton", command=self._evaluate_antifraud).pack(fill="x", pady=(12, 4))
        ttk.Button(left, text="Pick iPhone .ips Panic Log File...", command=self._pick_ips_file).pack(fill="x", pady=4)
        ttk.Button(left, text="Save Assessment to History", command=self._save_antifraud_session).pack(fill="x", pady=4)

        right = ttk.Frame(wrap, style="Card.TFrame", padding=12)
        right.pack(side="left", fill="both", expand=True)
        ttk.Label(right, text="Paste iPhone panic-full / ResetCounter (.ips) Log", style="Subhead.TLabel").pack(anchor="w")
        self.txt_panic_in = self._make_text(right, height=8)
        self.txt_panic_in.configure(state="normal")
        self.txt_panic_in.pack(fill="x", pady=(4, 8))
        ttk.Button(right, text="Analyze Panic Log Offline", command=self._analyze_panic_field).pack(anchor="w", pady=(0, 8))
        self.txt_antifraud_out = self._make_text(right, height=13)
        self.txt_antifraud_out.pack(fill="both", expand=True)
        self._set_text(self.txt_antifraud_out, "Complete flags or analyze a panic log, then click Evaluate Pre-Purchase Risk.")

    def _build_sync_tab(self) -> None:
        card = ttk.Frame(self.tab_sync, style="Card.TFrame", padding=16)
        card.pack(fill="x", padx=10, pady=10)
        ttk.Label(card, text="Offline Local LAN Sync Bridge (Windows ↔ PhoneProof Android & Agent)", style="Subhead.TLabel").pack(anchor="w")
        ttk.Label(
            card,
            text=(
                "1) Start the offline bridge server below (local Wi-Fi/Hotspot only — zero cloud).\n"
                "2) Paste the Bridge URL into PhoneProof Agent APK (sends live screen/touch/mic/3-min stress test straight to PC)\n"
                "   OR into PhoneProof Android Controller -> Windows PC Sync (push/pull full v1.0.0 sessions between phone & PC)."
            ),
            style="Muted.TLabel",
            wraplength=980,
        ).pack(anchor="w", pady=(4, 10))
        row = tk.Frame(card, bg=SURFACE)
        row.pack(fill="x")
        self.btn_bridge = ttk.Button(row, text="Start Sync Bridge", style="Primary.TButton", command=self._toggle_bridge)
        self.btn_bridge.pack(side="left", padx=(0, 8))
        ttk.Button(row, text="Copy Bridge URL", command=self._copy_bridge_url).pack(side="left", padx=(0, 8))
        ttk.Button(row, text="Import v1.0.0 JSON File...", command=self._import_json_file).pack(side="left")

        self.var_bridge_url = tk.StringVar(value="Bridge stopped.")
        tk.Entry(card, textvariable=self.var_bridge_url, state="readonly", readonlybackground=BG, fg=PRIMARY, font=("Consolas", 11)).pack(fill="x", pady=(10, 0))

        self.txt_sync_log = self._make_text(self.tab_sync, height=18)
        self.txt_sync_log.pack(fill="both", expand=True, padx=10, pady=(0, 10))
        self._set_text(self.txt_sync_log, "Bridge event log ready.\n")

    def _build_history_tab(self) -> None:
        top = ttk.Frame(self.tab_history, style="Card.TFrame", padding=10)
        top.pack(fill="x", padx=10, pady=(10, 6))
        ttk.Button(top, text="Refresh History", command=self._refresh_history).pack(side="left", padx=(0, 6))
        ttk.Button(top, text="Open Printable HTML→PDF Report", style="Primary.TButton", command=self._export_selected_report).pack(side="left", padx=(0, 6))
        ttk.Button(top, text="Export v1.0.0 JSON Bundle", command=self._export_selected_json).pack(side="left", padx=(0, 6))
        ttk.Button(top, text="Delete Selected", command=self._delete_selected).pack(side="left")

        cols = ("label", "target", "controller", "status", "updated", "id")
        self.tree = ttk.Treeview(self.tab_history, columns=cols, show="headings")
        for c, title, w in [
            ("label", "Device Label", 240),
            ("target", "Target", 90),
            ("controller", "Origin", 90),
            ("status", "Status", 120),
            ("updated", "Updated", 140),
            ("id", "Session UUID", 260),
        ]:
            self.tree.heading(c, text=title)
            self.tree.column(c, width=w, anchor="w")
        self.tree.pack(fill="both", expand=True, padx=10, pady=(0, 10))

    # --- Actions ---

    def _set_status(self, msg: str) -> None:
        self.root.after(0, lambda: self.lbl_status.configure(text=msg))

    def _scan_all(self) -> None:
        self._set_status("Scanning USB iPhone + Android...")

        def worker() -> None:
            ios = detect_and_scan_iphone(pull_crash_logs=True)
            and_res = detect_and_scan_android()
            self.last_iphone = ios
            self.last_android = and_res
            lines = [
                "=== iPhone USB Scan ===",
                f"Tool: {ios.tool_used} | Connected: {ios.connected} | Trusted: {ios.trusted}",
            ]
            if ios.connected:
                lines.append(f"Device: {ios.device_label} ({ios.product_type}) | iOS {ios.ios_version} ({ios.build_version})")
                if ios.battery_eval:
                    lines.append(f"Battery: {ios.battery_eval.summary}")
                hits = [p for p in ios.panic_files if p.report.panic_detected]
                lines.append(f"Panic logs pulled: {len(ios.panic_files)} | Alerts: {len(hits)}")
            for e in ios.errors:
                lines.append(f"  [Note] {e}")

            lines.extend([
                "",
                "=== Android USB / Fastboot Scan ===",
                f"ADB CLI: {and_res.adb_available} (Connected: {and_res.adb_connected}) | "
                f"Fastboot CLI: {and_res.fastboot_available} (Connected: {and_res.fastboot_connected})",
            ])
            if and_res.adb_connected:
                lines.append(f"Device: {and_res.device_label} | Battery: {and_res.battery_summary} ({and_res.battery_health_label})")
                lines.append(f"RAM: {and_res.ram_summary} | Bootloader Unlocked: {and_res.bootloader_unlocked}")
            elif and_res.fastboot_connected:
                lines.append(f"Fastboot Device: {and_res.device_label} | Unlocked: {and_res.bootloader_unlocked}")
            for e in and_res.errors:
                lines.append(f"  [Note] {e}")

            summary_text = "\n".join(lines)
            self.root.after(0, lambda: self._set_text(self.txt_overview, summary_text))
            self.root.after(0, lambda: self._render_iphone_detail(ios))
            self.root.after(0, lambda: self._render_android_detail(and_res))
            self._set_status("Scan finished")

        threading.Thread(target=worker, daemon=True).start()

    def _scan_iphone_async(self) -> None:
        self._set_status("Scanning iPhone USB...")

        def worker() -> None:
            ios = detect_and_scan_iphone(pull_crash_logs=True)
            self.last_iphone = ios
            self.root.after(0, lambda: self._render_iphone_detail(ios))
            self._set_status("iPhone scan complete")

        threading.Thread(target=worker, daemon=True).start()

    def _render_iphone_detail(self, ios: IphoneScanResult) -> None:
        lines = [
            f"CLI Tool     : {ios.tool_used}",
            f"Connected    : {ios.connected} | Trusted: {ios.trusted}",
            f"Device Label : {ios.device_label or '-'}",
            f"ProductType  : {ios.product_type or '-'} | Model: {ios.model_number}{ios.region_info}",
            f"iOS Version  : {ios.ios_version or '-'} ({ios.build_version or '-'})",
            f"CPU / Board  : {ios.cpu_architecture or '-'} / {ios.hardware_model or '-'}",
            f"Activation   : {ios.activation_state or '-'} | Supervised: {ios.is_supervised}",
            "",
            "--- Real Battery IORegistry ---",
            ios.battery_eval.summary if ios.battery_eval else "UNAVAILABLE",
            "",
            f"--- Auto-Pulled Panic/Reset Logs ({len(ios.panic_files)}) ---",
        ]
        for p in ios.panic_files:
            lines.append(f"• {p.filename}: {p.report.summary}")
            for f in p.report.findings:
                lines.append(f"   [{f.severity}] {f.subsystem}: {f.clue}")
        if ios.errors:
            lines.extend(["", "--- Errors / Setup Notes ---"] + [f"• {e}" for e in ios.errors])
        lines.extend(["", "--- Honest Limitations ---"] + [f"• {lim}" for lim in ios.limitations])
        self._set_text(self.txt_iphone, "\n".join(lines))

    def _save_iphone_session(self) -> None:
        if self.last_iphone is None:
            messagebox.showinfo("PhoneProof", "Run an iPhone scan first.")
            return
        bundle = self.last_iphone.to_inspection_bundle(os_version=self.os_label)
        self.store.upsert_bundle(bundle)
        self._refresh_history()
        messagebox.showinfo("Saved", f"Saved iPhone session {bundle.inspection_id[:8]} to local SQLite.")

    def _scan_android_async(self) -> None:
        self._set_status("Scanning Android USB / Fastboot...")

        def worker() -> None:
            res = detect_and_scan_android()
            self.last_android = res
            self.root.after(0, lambda: self._render_android_detail(res))
            self._set_status("Android scan complete")

        threading.Thread(target=worker, daemon=True).start()

    def _render_android_detail(self, res: AndroidScanResult) -> None:
        lines = [
            f"ADB Available      : {res.adb_available} | ADB Connected: {res.adb_connected}",
            f"Fastboot Available : {res.fastboot_available} | Fastboot Connected: {res.fastboot_connected}",
            f"Device Label       : {res.device_label or '-'}",
            f"Bootloader Unlocked: {res.bootloader_unlocked}",
            f"Battery            : {res.battery_summary or '-'} ({res.battery_health_label or '-'})",
            f"RAM                : {res.ram_summary or '-'}",
            f"Storage (/data)    : {res.storage_summary or '-'}",
            f"Display            : {res.display_summary or '-'}",
            f"Sensors / Radios   : {res.sensor_count} sensors | Wi-Fi={res.wifi_state} | BT={res.bt_state}",
        ]
        if res.props:
            lines.append("\n--- Allowlisted Properties ---")
            for k, v in sorted(res.props.items()):
                lines.append(f"  {k} = {v}")
        if res.fastboot_vars:
            lines.append("\n--- Safe Fastboot getvar ---")
            for k, v in sorted(res.fastboot_vars.items()):
                lines.append(f"  {k}: {v}")
        if res.errors:
            lines.append("\n--- Notes / Zero-Dev-Mode Alternative ---")
            for e in res.errors:
                lines.append(f"• {e}")
        self._set_text(self.txt_android, "\n".join(lines))

    def _save_android_session(self) -> None:
        if self.last_android is None:
            messagebox.showinfo("PhoneProof", "Run an Android scan first.")
            return
        bundle = self.last_android.to_inspection_bundle(os_version=self.os_label)
        self.store.upsert_bundle(bundle)
        self._refresh_history()
        messagebox.showinfo("Saved", f"Saved Android session {bundle.inspection_id[:8]} to local SQLite.")

    def _pick_ips_file(self) -> None:
        path = filedialog.askopenfilename(
            title="Select iPhone panic-full / ResetCounter .ips or .txt log",
            filetypes=[("iOS Panic Logs", "*.ips *.txt *.panic"), ("All Files", "*.*")],
        )
        if not path:
            return
        try:
            text = pathlib.Path(path).read_text(encoding="utf-8", errors="replace")[:262_144]
        except OSError as exc:
            messagebox.showerror("Read Error", str(exc))
            return
        self.txt_panic_in.delete("1.0", "end")
        self.txt_panic_in.insert("1.0", text)
        self._analyze_panic_field()

    def _analyze_panic_field(self) -> None:
        raw = self.txt_panic_in.get("1.0", "end").strip()
        rep = analyze_panic_log(raw)
        self.last_panic_alert = rep.panic_detected
        self._set_text(self.txt_antifraud_out, rep.format_text())

    def _evaluate_antifraud(self) -> None:
        raw_log = self.txt_panic_in.get("1.0", "end").strip()
        panic_text = ""
        if raw_log:
            rep = analyze_panic_log(raw_log)
            self.last_panic_alert = rep.panic_detected
            panic_text = "\n\n--- Panic Log ---\n" + rep.format_text()
        else:
            self.last_panic_alert = False

        cyc_text = ""
        try:
            age = int(self.ent_age.get().strip()) if self.ent_age.get().strip() else -1
            hp = int(self.ent_hp.get().strip()) if self.ent_hp.get().strip() else -1
            cyc = int(self.ent_cyc.get().strip()) if self.ent_cyc.get().strip() else -1
        except ValueError:
            age = hp = cyc = -1
        if age > 0 or hp > 0 or cyc >= 0:
            cres = evaluate_age_vs_cycles(age, hp, cyc)
            self.last_cycle_risk = cres.risk_level
            cyc_text = f"\n\n--- Battery Age vs Cycles ---\n{cres.risk_level}: {cres.explanation}"
        else:
            self.last_cycle_risk = "INCONCLUSIVE"

        inp = IntakeInput(
            oled_grey_glow=self.var_oled.get(),
            thick_chin_or_bad_corners=self.var_chin.get(),
            poor_tilt_or_dim=self.var_tilt.get(),
            true_tone_missing=self.var_tt.get(),
            apple_parts_history=self.var_apple_parts.get(),
            activation_or_carrier_locked=self.var_lock.get(),
            screw_marks_or_glue_lift=self.var_screw.get(),
            liquid_indicator_triggered=self.var_lci.get(),
            dust_under_camera_lens=self.var_dust.get(),
            panic_log_alert=self.last_panic_alert,
            cycle_mismatch_risk=self.last_cycle_risk,
            bootloader_unlocked=self.var_bl.get(),
        )
        assessment = evaluate_anti_tamper(inp)
        self._set_text(self.txt_antifraud_out, assessment.format_summary() + cyc_text + panic_text)

    def _save_antifraud_session(self) -> None:
        self._evaluate_antifraud()
        bundle = InspectionBundle.create_with_catalog(
            device_label="Anti-Fraud Intake Check",
            connection_summary="Manual / offline anti-tamper intake on PhoneProof Windows",
            os_version=self.os_label,
        )
        if self.var_oled.get():
            bundle.set_result("dsp_uniformity", TestStatus.FAIL, TestMethod.GUIDED_MANUAL, "OLED grey glow on #000000")
        elif self.var_tilt.get():
            bundle.set_result("dsp_uniformity", TestStatus.WARNING, TestMethod.GUIDED_MANUAL, "Off-angle shift / dim")
        if self.var_lci.get():
            bundle.set_result("phy_opening_liquid", TestStatus.FAIL, TestMethod.GUIDED_MANUAL, "LCI triggered")
        elif self.var_screw.get() or self.var_dust.get() or self.last_panic_alert or self.var_bl.get():
            bundle.set_result("phy_opening_liquid", TestStatus.WARNING, TestMethod.GUIDED_MANUAL, "Tamper / panic / unlocked flag")
        bundle.add_audit("ANTI_FRAUD_ASSESSMENT", self.txt_antifraud_out.get("1.0", "end").strip()[:1000])
        self.store.upsert_bundle(bundle)
        self._refresh_history()
        messagebox.showinfo("Saved", f"Saved Anti-Fraud session {bundle.inspection_id[:8]}.")

    def _toggle_bridge(self) -> None:
        if self.bridge.is_running:
            self.bridge.stop()
            self.btn_bridge.configure(text="Start Sync Bridge")
            self.var_bridge_url.set("Bridge stopped.")
            self._set_status("Bridge stopped")
        else:
            try:
                url = self.bridge.start()
            except OSError as exc:
                messagebox.showerror("Bridge Error", f"Could not start local server: {exc}")
                return
            self.btn_bridge.configure(text="Stop Sync Bridge")
            self.var_bridge_url.set(url)
            self._set_status("Sync Bridge LIVE")

    def _copy_bridge_url(self) -> None:
        if not self.bridge.is_running:
            messagebox.showinfo("PhoneProof", "Start the Sync Bridge first.")
            return
        self.root.clipboard_clear()
        self.root.clipboard_append(self.bridge.base_url)
        self._set_status("Bridge URL copied")

    def _log_bridge_event_threadsafe(self, msg: str) -> None:
        def _append() -> None:
            stamp = datetime.now().strftime("%H:%M:%S")
            self.txt_sync_log.configure(state="normal")
            self.txt_sync_log.insert("end", f"[{stamp}] {msg}\n")
            self.txt_sync_log.see("end")
            self.txt_sync_log.configure(state="disabled")
            self._refresh_history()

        self.root.after(0, _append)

    def _import_json_file(self) -> None:
        path = filedialog.askopenfilename(
            title="Import PhoneProof v1.0.0 InspectionBundle JSON",
            filetypes=[("JSON Files", "*.json"), ("All Files", "*.*")],
        )
        if not path:
            return
        try:
            data = json.loads(pathlib.Path(path).read_text(encoding="utf-8"))
            bundle = InspectionBundle.from_contract_dict(data)
            self.store.upsert_bundle(bundle)
            self._refresh_history()
            messagebox.showinfo("Imported", f"Imported session: {bundle.device_label} ({bundle.inspection_id[:8]})")
        except Exception as exc:
            messagebox.showerror("Import Failed", str(exc))

    def _refresh_history(self) -> None:
        for item in self.tree.get_children():
            self.tree.delete(item)
        for row in self.store.list_summaries(limit=200):
            self.tree.insert(
                "",
                "end",
                iid=row["id"],
                values=(
                    row["device_label"],
                    row["target_platform"],
                    row["controller_platform"],
                    row["status"],
                    _fmt_ms(row["updated_at_ms"]),
                    row["id"],
                ),
            )

    def _selected_id(self) -> str | None:
        sel = self.tree.selection()
        if not sel:
            messagebox.showinfo("PhoneProof", "Select an inspection row first.")
            return None
        return str(sel[0])

    def _export_selected_report(self) -> None:
        sid = self._selected_id()
        if not sid:
            return
        bundle = self.store.get_bundle(sid)
        if not bundle:
            return
        path, verify_id, _ = save_html_report(bundle)
        webbrowser.open(path.as_uri())
        messagebox.showinfo("Report Ready", f"Saved {path.name}\nVerify ID: {verify_id}\nUse Ctrl+P → Save as PDF.")

    def _export_selected_json(self) -> None:
        sid = self._selected_id()
        if not sid:
            return
        bundle = self.store.get_bundle(sid)
        if not bundle:
            return
        out = filedialog.asksaveasfilename(
            title="Export v1.0.0 InspectionBundle JSON",
            defaultextension=".json",
            initialfile=f"phoneproof-{sid[:8]}-v1.0.0.json",
            filetypes=[("JSON Files", "*.json")],
        )
        if not out:
            return
        pathlib.Path(out).write_text(json.dumps(bundle.to_contract_dict(), indent=2, ensure_ascii=False), encoding="utf-8")
        messagebox.showinfo("Exported", f"Saved {out}")

    def _delete_selected(self) -> None:
        sid = self._selected_id()
        if not sid:
            return
        if messagebox.askyesno("Delete Session", f"Delete inspection {sid[:8]} from local SQLite?"):
            self.store.delete_bundle(sid)
            self._refresh_history()

    def _on_close(self) -> None:
        self.bridge.stop()
        self.root.destroy()


def launch_gui() -> None:
    root = tk.Tk()
    PhoneProofWindowsApp(root)
    root.mainloop()
