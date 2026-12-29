"""Offline printable A4 HTML -> PDF inspection report generator with SHA-256 integrity hash."""

from __future__ import annotations

import hashlib
import html
import json
import pathlib
from datetime import datetime, timezone

from . import APP_VERSION, QR_PREFIX
from .models import InspectionBundle


def compute_bundle_sha256(bundle: InspectionBundle) -> str:
    canonical = json.dumps(bundle.to_contract_dict(), sort_keys=True, separators=(",", ":"), ensure_ascii=False)
    return hashlib.sha256(canonical.encode("utf-8")).hexdigest()


def render_html_report(bundle: InspectionBundle, shop_name: str = "PhoneProof Shop") -> tuple[str, str, str]:
    sha256_hex = compute_bundle_sha256(bundle)
    verification_id = f"PPW-{bundle.inspection_id[:8].upper()}-{sha256_hex[:6].upper()}"
    qr_payload = f"{QR_PREFIX}{verification_id}:{sha256_hex[:16]}"
    ts = datetime.fromtimestamp(bundle.updated_at_ms / 1000.0, tz=timezone.utc).strftime("%Y-%m-%d %H:%M UTC")

    status_counts: dict[str, int] = {}
    rows_html: list[str] = []
    for r in bundle.results:
        st = str(r.get("status", "NOT_TESTED"))
        status_counts[st] = status_counts.get(st, 0) + 1
        color = {
            "PASS": "#16a34a",
            "FAIL": "#dc2626",
            "WARNING": "#d97706",
            "UNAVAILABLE": "#64748b",
            "NOT_TESTED": "#64748b",
        }.get(st, "#64748b")
        rows_html.append(
            "<tr>"
            f"<td>{html.escape(str(r.get('category', '')))}</td>"
            f"<td>{html.escape(str(r.get('testName', r.get('testId', ''))))}</td>"
            f"<td style='font-weight:bold;color:{color}'>{html.escape(st)}</td>"
            f"<td>{html.escape(str(r.get('testMethod', '')))}</td>"
            f"<td>{html.escape(str(r.get('actualValue', '')))}</td>"
            f"<td>{html.escape(str(r.get('technicianNotes', '')))}</td>"
            "</tr>"
        )

    audit_html = "".join(
        f"<li><b>{html.escape(str(e.get('eventType', '')))}</b>: "
        f"{html.escape(str(e.get('summary', '')))}</li>"
        for e in bundle.audit_events
    )

    doc = f"""<!doctype html>
<html lang="en">
<head>
<meta charset="utf-8">
<title>PhoneProof Report — {html.escape(bundle.device_label)}</title>
<style>
  body {{ font-family: Segoe UI, Arial, sans-serif; color:#0f172a; max-width:980px; margin:24px auto; padding:0 16px; }}
  h1 {{ margin:0; color:#0f766e; }}
  .meta {{ background:#f1f5f9; border:1px solid #cbd5e1; border-radius:8px; padding:12px 16px; margin:14px 0; font-size:13px; }}
  .warn {{ background:#fef3c7; border:1px solid #f59e0b; border-radius:8px; padding:10px 14px; font-size:12px; margin:12px 0; }}
  table {{ width:100%; border-collapse:collapse; font-size:12px; margin-top:12px; }}
  th, td {{ border:1px solid #cbd5e1; padding:6px 8px; text-align:left; vertical-align:top; }}
  th {{ background:#e2e8f0; }}
  .small {{ font-family:monospace; font-size:11px; color:#334155; word-break:break-all; }}
  @media print {{ body {{ margin:0; }} }}
</style>
</head>
<body>
  <h1>{html.escape(shop_name)} — PhoneProof Inspection Report</h1>
  <div class="meta">
    <b>Device:</b> {html.escape(bundle.device_label)} &nbsp;|&nbsp;
    <b>Target Platform:</b> {html.escape(bundle.target_platform)} &nbsp;|&nbsp;
    <b>Controller:</b> {html.escape(bundle.controller_platform)} ({html.escape(APP_VERSION)})<br>
    <b>Inspection UUID:</b> <span class="small">{html.escape(bundle.inspection_id)}</span><br>
    <b>Verify ID:</b> {html.escape(verification_id)} &nbsp;|&nbsp;
    <b>Updated:</b> {html.escape(ts)}<br>
    <b>Transport:</b> {html.escape(bundle.connection_summary)}<br>
    <b>Counts:</b> PASS {status_counts.get('PASS', 0)} · WARN {status_counts.get('WARNING', 0)} ·
    FAIL {status_counts.get('FAIL', 0)} · UNAVAIL {status_counts.get('UNAVAILABLE', 0)} ·
    PENDING {status_counts.get('NOT_TESTED', 0)}
  </div>
  <div class="warn">
    <b>Honest Diagnostic Limitation:</b> This report does NOT certify a device as 100% original or future-defect-free.
    Even from a Windows PC, software cannot definitively detect a skilled display IC transfer or a replacement battery cell
    spot-welded onto an original BMS board.
  </div>
  <h2>Diagnostic Test Results</h2>
  <table>
    <thead><tr><th>Category</th><th>Test</th><th>Status</th><th>Method</th><th>Actual Value</th><th>Notes</th></tr></thead>
    <tbody>{"".join(rows_html)}</tbody>
  </table>
  <h2>Audit Trail</h2>
  <ul>{audit_html}</ul>
  <div class="meta small">
    <b>SHA-256 (Canonical v1.0.0 JSON):</b> {html.escape(sha256_hex)}<br>
    <b>Verification Payload:</b> {html.escape(qr_payload)}<br>
    Print tip: Use Browser Print (Ctrl+P) → "Save as PDF" for an offline A4 PDF copy.
  </div>
</body>
</html>
"""
    return doc, verification_id, sha256_hex


def save_html_report(
    bundle: InspectionBundle,
    output_dir: pathlib.Path | str | None = None,
    shop_name: str = "PhoneProof Shop",
) -> tuple[pathlib.Path, str, str]:
    target_dir = pathlib.Path(output_dir) if output_dir else (pathlib.Path.home() / ".phoneproof" / "reports")
    target_dir.mkdir(parents=True, exist_ok=True)
    html_doc, verify_id, sha256_hex = render_html_report(bundle, shop_name=shop_name)
    out_path = target_dir / f"phoneproof-{bundle.inspection_id[:8]}.html"
    out_path.write_text(html_doc, encoding="utf-8")
    return out_path, verify_id, sha256_hex
