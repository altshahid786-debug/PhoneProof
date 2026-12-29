"""PyInstaller-safe top-level launcher for PhoneProof Windows Desktop."""

from phoneproof_win.__main__ import main

if __name__ == "__main__":
    raise SystemExit(main())
