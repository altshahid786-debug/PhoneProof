"""Entrypoint for PhoneProof Windows Desktop."""

from __future__ import annotations

import argparse
import sys


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(
        prog="phoneproof-windows",
        description="PhoneProof Windows Desktop — Offline iPhone & Android Shop Diagnostic Workbench",
    )
    parser.add_argument(
        "--cli-scan",
        action="store_true",
        help="Run a quick read-only USB scan (iPhone + Android) and print JSON summary instead of launching the GUI.",
    )
    args = parser.parse_args(argv)

    if args.cli_scan:
        import json
        from .android_adapter import detect_and_scan_android
        from .iphone_adapter import detect_and_scan_iphone

        payload = {
            "iphone": detect_and_scan_iphone().to_dict(),
            "android": detect_and_scan_android().to_dict(),
        }
        print(json.dumps(payload, indent=2))
        return 0

    from .gui import launch_gui

    launch_gui()
    return 0


if __name__ == "__main__":
    sys.exit(main())
