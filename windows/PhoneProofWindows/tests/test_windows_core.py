"""Unit & integration tests for PhoneProof Windows core modules (no hardware required)."""

from __future__ import annotations

import json
import pathlib
import sys
import tempfile
import unittest
import urllib.error
import urllib.request

ROOT = pathlib.Path(__file__).resolve().parent.parent
if str(ROOT) not in sys.path:
    sys.path.insert(0, str(ROOT))

from phoneproof_win.analyzers import (
    IntakeInput,
    analyze_ios_battery_dict,
    analyze_panic_log,
    evaluate_age_vs_cycles,
    evaluate_anti_tamper,
    evaluate_stress_test,
)
from phoneproof_win.android_adapter import parse_dumpsys_battery, parse_fastboot_getvar, parse_meminfo
from phoneproof_win.database import InspectionStore
from phoneproof_win.iphone_adapter import IphoneScanResult, parse_battery_json_or_plist, parse_kv_output
from phoneproof_win.models import TEST_CATALOG, InspectionBundle, TargetPlatform, TestMethod, TestStatus
from phoneproof_win.report_html import render_html_report
from phoneproof_win.sync_server import LocalBridgeServer, is_local_private_ip


class PhoneProofWindowsTests(unittest.TestCase):
    def test_catalog_matches_shared_json_1_to_1(self) -> None:
        contract_path = ROOT.parent.parent / "docs/contracts/v1.0.0/test-catalog-v1.json"
        shared = json.loads(contract_path.read_text(encoding="utf-8"))["tests"]
        self.assertEqual(len(TEST_CATALOG), 29)
        self.assertEqual(TEST_CATALOG, shared)

    def test_analyzers_match_honesty_and_scoring_rules(self) -> None:
        s_chg = evaluate_stress_test(80, 81, 4050, 4100, 30.0, 31.0, 180, True)
        self.assertEqual(s_chg.risk_level, "INCONCLUSIVE")
        s_hi = evaluate_stress_test(80, 72, 4100, 3780, 30.0, 37.0, 180, False)
        self.assertEqual(s_hi.risk_level, "HIGH")
        self.assertEqual(s_hi.voltage_sag_mv, 320)

        cyc = evaluate_age_vs_cycles(30, 100, 15)
        self.assertEqual(cyc.risk_level, "HIGH")

        ios_bat = analyze_ios_battery_dict(
            {
                "CycleCount": 420,
                "DesignCapacity": 3279,
                "NominalChargeCapacity": 2850,
                "Voltage": 3920,
                "Temperature": 3150,
                "Serial": "F8Y1234",
            },
            ios_reported_pct=100,
        )
        self.assertAlmostEqual(ios_bat.calculated_health_pct or 0.0, 86.9, places=1)
        self.assertEqual(ios_bat.risk_level, "HIGH")

        panic = analyze_panic_log(
            '{"bug_type":"210"}\n{"panicString":"userspace watchdog timeout thermalmonitord prs0 mic1"}'
        )
        self.assertTrue(panic.panic_detected)
        self.assertIn("Charging-Port / Lower Flex", panic.format_text())

        tamper = evaluate_anti_tamper(
            IntakeInput(
                oled_grey_glow=True,
                apple_parts_history="UNKNOWN",
                bootloader_unlocked=True,
            )
        )
        self.assertEqual(tamper.risk, "HIGH TAMPER / REPAIR RISK")
        self.assertIn("cannot definitively detect", tamper.format_summary())

    def test_iphone_and_android_parsers(self) -> None:
        kv = parse_kv_output("DeviceName: Test iPhone\nProductType: iPhone15,2\n")
        self.assertEqual(kv["ProductType"], "iPhone15,2")

        plist_xml = (
            '<?xml version="1.0" encoding="UTF-8"?>'
            '<!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" '
            '"http://www.apple.com/DTDs/PropertyList-1.0.dtd">'
            '<plist version="1.0"><dict><key>IORegistry</key><dict>'
            '<key>CycleCount</key><integer>210</integer>'
            '<key>DesignCapacity</key><integer>3200</integer>'
            '<key>NominalChargeCapacity</key><integer>2950</integer>'
            '</dict></dict></plist>'
        )
        bdict = parse_battery_json_or_plist(plist_xml)
        self.assertEqual(bdict["CycleCount"], 210)

        bsum, bhealth, cycles = parse_dumpsys_battery(
            "level: 82\nscale: 100\nvoltage: 4120\ntemperature: 305\nhealth: 2\nCycle Count: 145\n"
        )
        self.assertIn("82%", bsum)
        self.assertEqual(bhealth, "Good")
        self.assertEqual(cycles, 145)

        mem = parse_meminfo("MemTotal:        8000000 kB\nMemAvailable:    4000000 kB\n")
        self.assertIn("total", mem)

        fb = parse_fastboot_getvar("(bootloader) product:lynx\n(bootloader) unlocked:yes\n(bootloader) secret_key:abc\n")
        self.assertEqual(fb["product"], "lynx")
        self.assertEqual(fb["unlocked"], "yes")
        self.assertNotIn("secret_key", fb)

    def test_sqlite_report_escaping_and_bundle_roundtrip(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            store = InspectionStore(pathlib.Path(tmp) / "test.db")
            scan = IphoneScanResult(
                tool_used="pymobiledevice3",
                connected=True,
                trusted=True,
                device_label="Shop <script>iPhone</script>",
                product_type="iPhone15,2",
                ios_version="18.2",
                build_version="22C152",
            )
            bundle = scan.to_inspection_bundle(os_version="Windows 11")
            bundle.set_result("bat_charging_obs", TestStatus.WARNING, TestMethod.GUIDED_MANUAL, "High sag")
            store.upsert_bundle(bundle)

            loaded = store.get_bundle(bundle.inspection_id)
            self.assertIsNotNone(loaded)
            assert loaded is not None
            self.assertEqual(loaded.controller_platform, "WINDOWS")
            self.assertEqual(loaded.target_platform, TargetPlatform.IOS.value)

            html_doc, verify_id, sha = render_html_report(loaded)
            self.assertIn("&lt;script&gt;iPhone&lt;/script&gt;", html_doc)
            self.assertNotIn("<script>iPhone</script>", html_doc)
            self.assertTrue(verify_id.startswith("PPW-"))
            self.assertEqual(len(sha), 64)

    def test_local_bridge_server_end_to_end(self) -> None:
        self.assertTrue(is_local_private_ip("127.0.0.1"))
        self.assertTrue(is_local_private_ip("192.168.1.50"))
        self.assertFalse(is_local_private_ip("8.8.8.8"))

        with tempfile.TemporaryDirectory() as tmp:
            store = InspectionStore(pathlib.Path(tmp) / "bridge.db")
            srv = LocalBridgeServer(store, port=0, token="deadbeef01234567")
            base = srv.start(bind_host="127.0.0.1")
            try:
                # Status check
                with urllib.request.urlopen(f"{base}/status", timeout=5) as r:
                    st = json.loads(r.read().decode("utf-8"))
                    self.assertTrue(st["ok"])
                    self.assertEqual(st["schemaVersion"], "1.0.0")

                # Wrong token rejected with 404
                with self.assertRaises(urllib.error.HTTPError) as ctx:
                    urllib.request.urlopen(base.replace("deadbeef01234567", "0000000000000000") + "/status", timeout=5)
                self.assertEqual(ctx.exception.code, 404)

                # Agent submit
                agent_payload = json.dumps(
                    {
                        "agentMode": True,
                        "deviceLabel": "Redmi Note 12",
                        "results": {"tch_zones": "PASS", "bat_charging_obs": "WARNING"},
                        "actualValues": {"bat_charging_obs": "Sag 280 mV"},
                        "fullSummary": "Agent native test",
                    }
                ).encode("utf-8")
                req = urllib.request.Request(
                    f"{base}/submit",
                    data=agent_payload,
                    headers={"Content-Type": "application/json"},
                    method="POST",
                )
                with urllib.request.urlopen(req, timeout=5) as r:
                    resp = json.loads(r.read().decode("utf-8"))
                    self.assertTrue(resp["ok"])
                    agent_id = resp["inspectionId"]

                # Android v1.0.0 bundle push
                pushed = InspectionBundle.create_with_catalog("Pixel 8", TargetPlatform.ANDROID)
                pushed.controller_platform = "ANDROID"
                req2 = urllib.request.Request(
                    f"{base}/bundle",
                    data=json.dumps(pushed.to_contract_dict()).encode("utf-8"),
                    headers={"Content-Type": "application/json"},
                    method="POST",
                )
                with urllib.request.urlopen(req2, timeout=5) as r:
                    self.assertEqual(r.status, 200)

                # List & Pull
                with urllib.request.urlopen(f"{base}/bundles", timeout=5) as r:
                    items = json.loads(r.read().decode("utf-8"))["bundles"]
                    ids = {i["id"] for i in items}
                    self.assertIn(agent_id, ids)
                    self.assertIn(pushed.inspection_id, ids)

                with urllib.request.urlopen(f"{base}/bundle/{pushed.inspection_id}", timeout=5) as r:
                    fetched = json.loads(r.read().decode("utf-8"))
                    self.assertEqual(fetched["inspection"]["deviceLabel"], "Pixel 8")
            finally:
                srv.stop()


if __name__ == "__main__":
    unittest.main()
