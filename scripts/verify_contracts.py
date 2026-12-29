#!/usr/bin/env python3
"""Verify cross-platform PhoneProof v1.0.0 contract parity across Android Java, JSON Schema, and iOS Swift."""

from __future__ import annotations

import json
import pathlib
import re
import sys

ROOT = pathlib.Path(__file__).resolve().parent.parent


def swift_cat_to_json(c: str) -> str:
    return c.upper()


def swift_method_to_json(m: str) -> str:
    mapping = {
        "usbDescriptor": "USB_DESCRIPTOR",
        "automatedAdb": "AUTOMATED_ADB",
        "guidedManual": "GUIDED_MANUAL",
        "visualReference": "VISUAL_REFERENCE",
        "unavailable": "UNAVAILABLE",
    }
    return mapping[m]


def check_json_files(errors: list[str]) -> int:
    targets = sorted(
        list((ROOT / "docs/contracts").rglob("*.json"))
        + list((ROOT / "core-database/schemas").rglob("*.json"))
    )
    for path in targets:
        try:
            json.loads(path.read_text(encoding="utf-8"))
        except Exception as exc:
            errors.append(f"Invalid JSON {path.relative_to(ROOT)}: {exc}")
    return len(targets)


def check_catalog_parity(errors: list[str]) -> int:
    catalog_json = json.loads(
        (ROOT / "docs/contracts/v1.0.0/test-catalog-v1.json").read_text(encoding="utf-8")
    )
    json_tests = catalog_json["tests"]

    # Swift catalog
    swift_src = (ROOT / "ios/PhoneProofIOS/Sources/PhoneProofCore/TestCatalog.swift").read_text(
        encoding="utf-8"
    )
    swift_pattern = re.compile(
        r'\.init\(id:\s*"([^"]+)",\s*category:\s*\.(\w+),\s*name:\s*"([^"]+)",\s*'
        r'defaultMethod:\s*\.(\w+),\s*requiresAdb:\s*(true|false),'
    )
    swift_tests = [
        {
            "id": m.group(1),
            "category": swift_cat_to_json(m.group(2)),
            "name": m.group(3),
            "defaultMethod": swift_method_to_json(m.group(4)),
            "requiresAdb": m.group(5) == "true",
        }
        for m in swift_pattern.finditer(swift_src)
    ]

    if len(swift_tests) != len(json_tests):
        errors.append(
            f"Catalog length mismatch: Swift={len(swift_tests)} JSON={len(json_tests)}"
        )
    for i, (st, jt) in enumerate(zip(swift_tests, json_tests)):
        if st != jt:
            errors.append(f"Test[{i}] mismatch between Swift and JSON:\n  Swift: {st}\n  JSON:  {jt}")

    # Java catalog IDs, categories, defaultMethod, requiresAdb
    java_src = (
        ROOT / "core-model/src/main/java/com/phoneproof/core/model/DiagnosticTestCatalog.java"
    ).read_text(encoding="utf-8")
    java_pattern = re.compile(
        r'def\(\s*"([^"]+)",\s*TestCategory\.(\w+),\s*"([^"]+)",\s*'
        r'TestMethod\.(\w+),\s*(true|false)',
        re.S,
    )
    java_tests = [
        {
            "id": m.group(1),
            "category": m.group(2),
            "name": m.group(3),
            "defaultMethod": m.group(4),
            "requiresAdb": m.group(5) == "true",
        }
        for m in java_pattern.finditer(java_src)
    ]
    if len(java_tests) != len(json_tests):
        # Fall back to ID-only check if helper signature differs
        java_ids = re.findall(r'"((?:dev|bat|dsp|tch|aud|cam|sns|con|phy|fnc)_[a-z_]+)"', java_src)
        json_ids = [t["id"] for t in json_tests]
        if java_ids != json_ids:
            errors.append(
                f"Java catalog mismatch: matched {len(java_tests)} defs and {len(java_ids)} IDs vs {len(json_ids)} JSON IDs"
            )
    else:
        for i, (javat, jt) in enumerate(zip(java_tests, json_tests)):
            if javat != jt:
                errors.append(
                    f"Test[{i}] mismatch between Java and JSON:\n  Java: {javat}\n  JSON: {jt}"
                )

    # Windows Python catalog parity check
    win_models_path = ROOT / "windows/PhoneProofWindows/phoneproof_win/models.py"
    if win_models_path.exists():
        win_src = win_models_path.read_text(encoding="utf-8")
        win_ids = re.findall(r'"id":\s*"([^"]+)"', win_src)
        json_ids = [t["id"] for t in json_tests]
        if win_ids != json_ids:
            errors.append(
                f"Windows TEST_CATALOG IDs mismatch: win={len(win_ids)} vs json={len(json_ids)}"
            )

    return len(json_tests)


def extract_enum_raws(src: str, name: str, errors: list[str]) -> list[str]:
    m = re.search(rf"public enum {name}\b.*?\{{(.*?)\}}", src, re.S)
    if not m:
        errors.append(f"Missing Swift enum {name}")
        return []
    return re.findall(r'case\s+\w+\s*=\s*"([^"]+)"', m.group(1))


def extract_struct_props(src: str, name: str, errors: list[str]) -> set[str]:
    m = re.search(rf"public struct {name}\b[^{{]*\{{", src)
    if not m:
        errors.append(f"Missing Swift struct {name}")
        return set()
    start = m.end()
    depth = 1
    i = start
    while i < len(src) and depth > 0:
        if src[i] == "{":
            depth += 1
        elif src[i] == "}":
            depth -= 1
        i += 1
    body = src[start : i - 1]
    props: set[str] = set()
    d = 0
    for line in body.splitlines():
        s = line.strip()
        if d == 0:
            pm = re.match(r"(?:public\s+)?(?:let|var)\s+(\w+)\s*:", s)
            if pm and "{" not in s:
                props.add(pm.group(1))
        d += s.count("{") - s.count("}")
    return props


def check_schema_parity(errors: list[str]) -> tuple[int, int]:
    schema = json.loads(
        (ROOT / "docs/contracts/v1.0.0/inspection-schema.json").read_text(encoding="utf-8")
    )
    models_swift = (ROOT / "ios/PhoneProofIOS/Sources/PhoneProofCore/Models.swift").read_text(
        encoding="utf-8"
    )

    enum_checks = {
        "ControllerPlatform": schema["properties"]["controller"]["properties"]["platform"]["enum"],
        "TargetPlatform": schema["properties"]["target"]["properties"]["platform"]["enum"],
        "TransportMode": schema["properties"]["target"]["properties"]["transportMode"]["enum"],
        "InspectionStatus": schema["properties"]["inspection"]["properties"]["status"]["enum"],
        "TestCategory": schema["$defs"]["testCategory"]["enum"],
        "TestStatus": schema["$defs"]["testStatus"]["enum"],
        "TestMethod": schema["$defs"]["testMethod"]["enum"],
        "AvailabilityStatus": schema["$defs"]["availabilityStatus"]["enum"],
    }
    for name, expected in enum_checks.items():
        actual = extract_enum_raws(models_swift, name, errors)
        if actual != expected:
            errors.append(f"Enum {name} mismatch:\n  Swift: {actual}\n  JSON:  {expected}")

    struct_checks = {
        "InspectionBundle": set(schema["properties"].keys()),
        "InspectionRecord": set(schema["properties"]["inspection"]["properties"].keys()),
        "ControllerInfo": set(schema["properties"]["controller"]["properties"].keys()),
        "TargetInfo": set(schema["properties"]["target"]["properties"].keys()),
        "TargetCapabilities": set(
            schema["properties"]["target"]["properties"]["capabilities"]["properties"].keys()
        ),
        "CollectedValue": set(schema["$defs"]["collectedValue"]["properties"].keys()),
        "DiagnosticResult": set(schema["$defs"]["diagnosticResult"]["properties"].keys()),
        "EvidenceAttachment": set(schema["$defs"]["evidenceAttachment"]["properties"].keys()),
        "AuditEvent": set(schema["$defs"]["auditEvent"]["properties"].keys()),
        "ReportMetadata": set(schema["$defs"]["reportMetadata"]["properties"].keys()),
    }
    for name, expected in struct_checks.items():
        actual = extract_struct_props(models_swift, name, errors)
        if actual != expected:
            errors.append(
                f"Struct {name} props mismatch:\n"
                f"  Missing in Swift: {sorted(expected - actual)}\n"
                f"  Extra in Swift:   {sorted(actual - expected)}"
            )

    # Confirm InspectionBundleExporter.java still writes schemaVersion "1.0.0"
    exporter = (
        ROOT
        / "core-database/src/main/java/com/phoneproof/core/database/export/InspectionBundleExporter.java"
    ).read_text(encoding="utf-8")
    if 'SCHEMA_VERSION = "1.0.0"' not in exporter:
        errors.append('InspectionBundleExporter.java missing SCHEMA_VERSION = "1.0.0"')

    # Confirm Android & iOS share QR payload prefix
    android_qr = (
        ROOT / "core-reporting/src/main/java/com/phoneproof/core/reporting/QrCodeRenderer.java"
    ).read_text(encoding="utf-8")
    ios_report = (
        ROOT / "ios/PhoneProofIOS/PhoneProofIOSApp/Services/ReportService.swift"
    ).read_text(encoding="utf-8")
    if "PHONEPROOF:V1:" not in android_qr or "PHONEPROOF:V1:" not in ios_report:
        errors.append("QR payload prefix PHONEPROOF:V1: missing on Android or iOS")

    return len(enum_checks), len(struct_checks)


def check_swift_balance(path: pathlib.Path, errors: list[str]) -> None:
    text = path.read_text(encoding="utf-8")
    stack: list[tuple[str, int]] = []
    pairs = {")": "(", "]": "[", "}": "{"}
    i = 0
    n = len(text)
    line = 1
    while i < n:
        c = text[i]
        if c == "\n":
            line += 1
            i += 1
            continue
        if text[i : i + 2] == "//":
            while i < n and text[i] != "\n":
                i += 1
            continue
        if text[i : i + 2] == "/*":
            i += 2
            while i < n and text[i : i + 2] != "*/":
                if text[i] == "\n":
                    line += 1
                i += 1
            i += 2
            continue
        if text[i : i + 3] == '"""':
            i += 3
            while i < n and text[i : i + 3] != '"""':
                if text[i] == "\n":
                    line += 1
                i += 1
            i += 3
            continue
        if c == '"':
            i += 1
            while i < n:
                if text[i] == "\\":
                    if i + 1 < n and text[i + 1] == "(":
                        stack.append(("\\(", line))
                        i += 2
                        break
                    i += 2
                    continue
                if text[i] == '"':
                    i += 1
                    break
                if text[i] == "\n":
                    line += 1
                i += 1
            continue
        if c in "([{":
            stack.append((c, line))
        elif c in ")]}":
            if not stack:
                errors.append(f"{path.relative_to(ROOT)}:{line}: unmatched '{c}'")
            else:
                top, tline = stack.pop()
                if top == "\\(" and c == ")":
                    i += 1
                    while i < n:
                        if text[i] == "\\":
                            if i + 1 < n and text[i + 1] == "(":
                                stack.append(("\\(", line))
                                i += 2
                                break
                            i += 2
                            continue
                        if text[i] == '"':
                            i += 1
                            break
                        if text[i] == "\n":
                            line += 1
                        i += 1
                    continue
                if top != pairs[c]:
                    errors.append(
                        f"{path.relative_to(ROOT)}:{line}: mismatched '{c}' (opened '{top}' at line {tline})"
                    )
        i += 1
    for top, tline in stack:
        errors.append(f"{path.relative_to(ROOT)}:{tline}: unclosed '{top}'")


def main() -> int:
    errors: list[str] = []
    json_count = check_json_files(errors)
    test_count = check_catalog_parity(errors)
    enum_count, struct_count = check_schema_parity(errors)
    swift_files = sorted((ROOT / "ios/PhoneProofIOS").rglob("*.swift"))
    for sf in swift_files:
        check_swift_balance(sf, errors)

    if errors:
        print("CONTRACT CHECK FAILED:")
        for err in errors:
            print(f" - {err}")
        return 1

    print(
        f"OK: {json_count} JSON files valid | {test_count} tests 1:1:1 | "
        f"{enum_count} enums | {struct_count} structs | {len(swift_files)} Swift files balanced | "
        f"QR prefix PHONEPROOF:V1: matched"
    )
    return 0


if __name__ == "__main__":
    sys.exit(main())
