"""Offline, token-protected HTTP Local Bridge Server connecting PhoneProof Windows <-> Android.

Accepts:
  - GET  /t/<token>                 -> Status page
  - GET  /t/<token>/status          -> JSON bridge status
  - POST /t/<token>/submit          -> PhoneProof Agent APK payload (compatible out-of-the-box!)
  - POST /t/<token>/agent-submit    -> Alias for PhoneProof Agent APK payload
  - POST /t/<token>/bundle          -> v1.0.0 InspectionBundle JSON from PhoneProof Android app
  - GET  /t/<token>/bundles         -> List Windows SQLite inspection summaries
  - GET  /t/<token>/bundle/<uuid>   -> Fetch a full v1.0.0 InspectionBundle JSON

Security:
  - Random 16-hex token per session; wrong token -> 404.
  - Strictly enforces loopback / RFC-1918 private LAN client IP addresses.
  - Request body capped at 1 MB; zero cloud/internet outbound calls.
"""

from __future__ import annotations

import ipaddress
import json
import re
import secrets
import socket
import threading
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from typing import Any, Callable

from . import APP_VERSION, SCHEMA_VERSION
from .database import InspectionStore
from .models import (
    InspectionBundle,
    TargetPlatform,
    TestMethod,
    TestStatus,
    TransportMode,
)

MAX_BODY_BYTES = 1_048_576
UUID_RE = re.compile(r"^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$")


def detect_lan_ip() -> str:
    try:
        with socket.socket(socket.AF_INET, socket.SOCK_DGRAM) as s:
            s.connect(("192.168.1.1", 80))
            ip = s.getsockname()[0]
            if ip and not ip.startswith("127."):
                return ip
    except OSError:
        pass
    try:
        host_ip = socket.gethostbyname(socket.gethostname())
        if host_ip:
            return host_ip
    except OSError:
        pass
    return "127.0.0.1"


def is_local_private_ip(addr: str) -> bool:
    try:
        ip = ipaddress.ip_address(addr)
        if ip.is_loopback or ip.is_private:
            return True
        if isinstance(ip, ipaddress.IPv6Address) and ip.ipv4_mapped:
            mapped = ip.ipv4_mapped
            return mapped.is_loopback or mapped.is_private
        return False
    except ValueError:
        return False


def agent_payload_to_bundle(data: dict[str, Any]) -> InspectionBundle:
    label = str(data.get("deviceLabel") or "PhoneProof Agent Target").strip()
    notes = str(data.get("notes") or "").strip()
    full_summary = str(data.get("fullSummary") or "").strip()
    bundle = InspectionBundle.create_with_catalog(
        device_label=label,
        target_platform=TargetPlatform.ANDROID,
        connection_summary="Synced from PhoneProof Agent APK over local LAN (zero Developer Mode)",
        notes=notes,
        transport_mode=TransportMode.GUIDED_MANUAL,
        os_version="Windows Bridge",
    )
    results = data.get("results") or {}
    actuals = data.get("actualValues") or {}
    if isinstance(results, dict):
        for test_id, status_raw in results.items():
            st = str(status_raw).strip().upper()
            if st in {s.value for s in TestStatus}:
                bundle.set_result(
                    test_id,
                    st,
                    TestMethod.GUIDED_MANUAL,
                    str(actuals.get(test_id, "")),
                    "Received from PhoneProof Agent APK (zero Developer Mode).",
                )
    if full_summary:
        bundle.add_audit("AGENT_SYNC_RECEIVED", full_summary[:500])
    else:
        bundle.add_audit("AGENT_SYNC_RECEIVED", f"Received {len(results)} test results from PhoneProof Agent.")
    return bundle


class LocalBridgeServer:
    def __init__(
        self,
        store: InspectionStore,
        port: int = 8766,
        token: str | None = None,
        on_event: Callable[[str], None] | None = None,
    ) -> None:
        self.store = store
        self.port = port
        self.token = token or secrets.token_hex(8)
        self.on_event = on_event
        self._httpd: ThreadingHTTPServer | None = None
        self._thread: threading.Thread | None = None
        self.bound_port = port
        self.lan_ip = "127.0.0.1"

    @property
    def is_running(self) -> bool:
        return self._httpd is not None

    @property
    def base_url(self) -> str:
        return f"http://{self.lan_ip}:{self.bound_port}/t/{self.token}"

    def start(self, bind_host: str = "0.0.0.0") -> str:
        if self._httpd is not None:
            return self.base_url
        bridge = self

        class Handler(BaseHTTPRequestHandler):
            def log_message(self, format: str, *args: Any) -> None:  # noqa: A002
                return

            def _send_json(self, code: int, obj: Any) -> None:
                body = json.dumps(obj, ensure_ascii=False).encode("utf-8")
                self.send_response(code)
                self.send_header("Content-Type", "application/json; charset=utf-8")
                self.send_header("Content-Length", str(len(body)))
                self.send_header("Cache-Control", "no-store")
                self.end_headers()
                self.wfile.write(body)

            def _send_text(self, code: int, text: str, ctype: str = "text/plain; charset=utf-8") -> None:
                body = text.encode("utf-8")
                self.send_response(code)
                self.send_header("Content-Type", ctype)
                self.send_header("Content-Length", str(len(body)))
                self.send_header("Cache-Control", "no-store")
                self.end_headers()
                self.wfile.write(body)

            def _check_local(self) -> bool:
                client_ip = self.client_address[0]
                if not is_local_private_ip(client_ip):
                    self._send_text(403, "Forbidden: local LAN/loopback only")
                    return False
                return True

            def _read_json(self) -> dict[str, Any] | None:
                try:
                    length = int(self.headers.get("Content-Length", "0"))
                except ValueError:
                    self._send_text(400, "Invalid Content-Length")
                    return None
                if length <= 0 or length > MAX_BODY_BYTES:
                    self._send_text(413, "Payload size must be between 1 byte and 1 MB")
                    return None
                raw = self.rfile.read(length)
                try:
                    parsed = json.loads(raw.decode("utf-8"))
                except (UnicodeDecodeError, json.JSONDecodeError):
                    self._send_text(400, "Invalid UTF-8 JSON body")
                    return None
                if not isinstance(parsed, dict):
                    self._send_text(400, "JSON root must be an object")
                    return None
                return parsed

            def do_GET(self) -> None:  # noqa: N802
                if not self._check_local():
                    return
                path = self.path.split("?", 1)[0]
                prefix = f"/t/{bridge.token}"
                if path == prefix:
                    html = (
                        "<!doctype html><html><body style='background:#0b0f17;color:#f1f5f9;"
                        "font-family:sans-serif;padding:24px'>"
                        "<h2 style='color:#2dd4bf'>PhoneProof Windows Sync Bridge Active</h2>"
                        "<p>Use this exact base URL in <b>PhoneProof Agent</b> or "
                        "<b>PhoneProof Android → Windows PC Sync</b>.</p>"
                        f"<code>{bridge.base_url}</code></body></html>"
                    )
                    self._send_text(200, html, "text/html; charset=utf-8")
                    return
                if path == f"{prefix}/status":
                    summaries = bridge.store.list_summaries(limit=200)
                    self._send_json(
                        200,
                        {
                            "ok": True,
                            "app": "PhoneProof Windows",
                            "appVersion": APP_VERSION,
                            "schemaVersion": SCHEMA_VERSION,
                            "bundleCount": len(summaries),
                        },
                    )
                    return
                if path == f"{prefix}/bundles":
                    self._send_json(200, {"bundles": bridge.store.list_summaries(limit=100)})
                    return
                if path.startswith(f"{prefix}/bundle/"):
                    bid = path[len(f"{prefix}/bundle/") :].strip()
                    if not UUID_RE.match(bid):
                        self._send_text(400, "Invalid bundle UUID")
                        return
                    bundle = bridge.store.get_bundle(bid)
                    if bundle is None:
                        self._send_text(404, "Bundle not found")
                        return
                    self._send_json(200, bundle.to_contract_dict())
                    return
                self._send_text(404, "Not Found")

            def do_POST(self) -> None:  # noqa: N802
                if not self._check_local():
                    return
                path = self.path.split("?", 1)[0]
                prefix = f"/t/{bridge.token}"
                if path in (f"{prefix}/submit", f"{prefix}/agent-submit"):
                    data = self._read_json()
                    if data is None:
                        return
                    bundle = agent_payload_to_bundle(data)
                    bridge.store.upsert_bundle(bundle)
                    if bridge.on_event:
                        bridge.on_event(f"Received Agent report: {bundle.device_label} ({bundle.inspection_id[:8]})")
                    self._send_json(200, {"ok": True, "inspectionId": bundle.inspection_id})
                    return
                if path == f"{prefix}/bundle":
                    data = self._read_json()
                    if data is None:
                        return
                    try:
                        bundle = InspectionBundle.from_contract_dict(data)
                    except (KeyError, ValueError, TypeError) as exc:
                        self._send_text(400, f"Invalid v1.0.0 bundle: {exc}")
                        return
                    bridge.store.upsert_bundle(bundle)
                    if bridge.on_event:
                        bridge.on_event(
                            f"Synced Android bundle: {bundle.device_label} ({bundle.inspection_id[:8]})"
                        )
                    self._send_json(200, {"ok": True, "inspectionId": bundle.inspection_id})
                    return
                self._send_text(404, "Not Found")

        self._httpd = ThreadingHTTPServer((bind_host, self.port), Handler)
        self.bound_port = self._httpd.server_address[1]
        self.lan_ip = "127.0.0.1" if bind_host == "127.0.0.1" else detect_lan_ip()
        self._thread = threading.Thread(target=self._httpd.serve_forever, daemon=True, name="pp-win-bridge")
        self._thread.start()
        if self.on_event:
            self.on_event(f"Bridge started at {self.base_url}")
        return self.base_url

    def stop(self) -> None:
        if self._httpd is not None:
            try:
                self._httpd.shutdown()
                self._httpd.server_close()
            except OSError:
                pass
            self._httpd = None
        self._thread = None
        if self.on_event:
            self.on_event("Bridge stopped.")
