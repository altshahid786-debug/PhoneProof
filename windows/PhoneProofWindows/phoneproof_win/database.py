"""Offline SQLite persistence for PhoneProof Windows inspection history (UUID primary keys)."""

from __future__ import annotations

import json
import pathlib
import sqlite3
from typing import Any

from .models import InspectionBundle


def default_db_path() -> pathlib.Path:
    base = pathlib.Path.home() / ".phoneproof"
    base.mkdir(parents=True, exist_ok=True)
    return base / "phoneproof_windows.db"


class InspectionStore:
    def __init__(self, db_path: pathlib.Path | str | None = None) -> None:
        self.db_path = pathlib.Path(db_path) if db_path else default_db_path()
        self.db_path.parent.mkdir(parents=True, exist_ok=True)
        self._init_schema()

    def _connect(self) -> sqlite3.Connection:
        conn = sqlite3.connect(str(self.db_path))
        conn.row_factory = sqlite3.Row
        return conn

    def _init_schema(self) -> None:
        with self._connect() as conn:
            conn.execute(
                """
                CREATE TABLE IF NOT EXISTS inspections (
                    id TEXT PRIMARY KEY,
                    device_label TEXT NOT NULL,
                    target_platform TEXT NOT NULL,
                    controller_platform TEXT NOT NULL,
                    status TEXT NOT NULL,
                    updated_at_ms INTEGER NOT NULL,
                    bundle_json TEXT NOT NULL
                )
                """
            )
            conn.execute(
                """
                CREATE TABLE IF NOT EXISTS shop_settings (
                    key TEXT PRIMARY KEY,
                    value TEXT NOT NULL
                )
                """
            )

    def upsert_bundle(self, bundle: InspectionBundle) -> None:
        payload = json.dumps(bundle.to_contract_dict(), ensure_ascii=False, indent=2)
        with self._connect() as conn:
            conn.execute(
                """
                INSERT INTO inspections (
                    id, device_label, target_platform, controller_platform, status, updated_at_ms, bundle_json
                ) VALUES (?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT(id) DO UPDATE SET
                    device_label = excluded.device_label,
                    target_platform = excluded.target_platform,
                    controller_platform = excluded.controller_platform,
                    status = excluded.status,
                    updated_at_ms = excluded.updated_at_ms,
                    bundle_json = excluded.bundle_json
                """,
                (
                    bundle.inspection_id,
                    bundle.device_label,
                    bundle.target_platform,
                    bundle.controller_platform,
                    bundle.status,
                    bundle.updated_at_ms,
                    payload,
                ),
            )

    def get_bundle(self, inspection_id: str) -> InspectionBundle | None:
        with self._connect() as conn:
            row = conn.execute(
                "SELECT bundle_json FROM inspections WHERE id = ?",
                (inspection_id,),
            ).fetchone()
        if not row:
            return None
        return InspectionBundle.from_contract_dict(json.loads(row["bundle_json"]))

    def list_summaries(self, limit: int = 100) -> list[dict[str, Any]]:
        with self._connect() as conn:
            rows = conn.execute(
                """
                SELECT id, device_label, target_platform, controller_platform, status, updated_at_ms
                FROM inspections
                ORDER BY updated_at_ms DESC
                LIMIT ?
                """,
                (limit,),
            ).fetchall()
        return [dict(r) for r in rows]

    def delete_bundle(self, inspection_id: str) -> None:
        with self._connect() as conn:
            conn.execute("DELETE FROM inspections WHERE id = ?", (inspection_id,))

    def get_setting(self, key: str, default: str = "") -> str:
        with self._connect() as conn:
            row = conn.execute("SELECT value FROM shop_settings WHERE key = ?", (key,)).fetchone()
        return str(row["value"]) if row else default

    def set_setting(self, key: str, value: str) -> None:
        with self._connect() as conn:
            conn.execute(
                """
                INSERT INTO shop_settings (key, value) VALUES (?, ?)
                ON CONFLICT(key) DO UPDATE SET value = excluded.value
                """,
                (key, value),
            )
