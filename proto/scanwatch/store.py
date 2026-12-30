"""Local SQLite store for raw vasistas data (data/ is gitignored)."""
from __future__ import annotations

import json
import sqlite3
from pathlib import Path

from .session import Epoch
from .wpp import Obj

DB_PATH = Path(__file__).resolve().parents[2] / "data" / "scanwatch.sqlite"

SCHEMA = """
CREATE TABLE IF NOT EXISTS sample (
    device   TEXT    NOT NULL,
    category TEXT    NOT NULL,
    utc      INTEGER NOT NULL,
    obj      TEXT    NOT NULL,          -- WPP object name, e.g. VasistasHeartrate
    fields   TEXT    NOT NULL,          -- JSON
    PRIMARY KEY (device, category, utc, obj)
);
-- uid is 0 for every measurement on the ScanWatch 2, so the time is the key.
CREATE TABLE IF NOT EXISTS measure2 (
    device TEXT NOT NULL, utc INTEGER NOT NULL, type INTEGER NOT NULL,
    value REAL NOT NULL, raw TEXT NOT NULL,
    PRIMARY KEY (device, utc, type)
);
CREATE TABLE IF NOT EXISTS signal2 (
    device TEXT NOT NULL, utc INTEGER NOT NULL, signal_type INTEGER NOT NULL,
    meta TEXT NOT NULL, samples BLOB NOT NULL,
    PRIMARY KEY (device, utc, signal_type)
);
DROP TABLE IF EXISTS measure;
DROP TABLE IF EXISTS signal;
CREATE TABLE IF NOT EXISTS sync_state (
    device   TEXT NOT NULL,
    category TEXT NOT NULL,
    last_utc INTEGER NOT NULL,
    PRIMARY KEY (device, category)
);
"""


class Store:
    def __init__(self, path: Path = DB_PATH):
        path.parent.mkdir(exist_ok=True)
        self.db = sqlite3.connect(path)
        self.db.executescript(SCHEMA)

    def last_utc(self, device: str, category: str) -> int:
        row = self.db.execute("SELECT last_utc FROM sync_state WHERE device=? AND category=?",
                              (device, category)).fetchone()
        return row[0] if row else 0

    def save_epochs(self, device: str, category: str, epochs: list[Epoch]) -> int:
        rows = 0
        last = self.last_utc(device, category)
        with self.db:
            for ep in epochs:
                # The same object type can repeat inside one epoch; keep each one.
                seen: dict[str, int] = {}
                for o in ep.objs:
                    n = seen.get(o.name, 0)
                    seen[o.name] = n + 1
                    key = o.name if n == 0 else f"{o.name}#{n}"
                    self.db.execute("INSERT OR REPLACE INTO sample VALUES (?,?,?,?,?)",
                                    (device, category, ep.utc, key, json.dumps(o.to_json())))
                    rows += 1
                last = max(last, ep.utc)
            self.db.execute("INSERT OR REPLACE INTO sync_state VALUES (?,?,?)", (device, category, last))
        return rows

    def save_objects(self, device: str, category: str, utc: int, objs: list[Obj]) -> None:
        self.save_epochs(device, category, [Epoch(utc, objs)])

    def save_measure(self, device: str, m) -> None:
        utc = m.meta.get("time")
        raw = json.dumps({"meta": m.meta.to_json(), "extra": [o.to_json() for o in m.extra]})
        with self.db:
            for typ, value in m.values():
                self.db.execute("INSERT OR REPLACE INTO measure2 VALUES (?,?,?,?,?)",
                                (device, utc, typ, value, raw))

    def save_signal(self, device: str, m) -> None:
        meta = [o.to_json() for o in ([m.signal_meta] if m.signal_meta else []) + m.extra]
        with self.db:
            self.db.execute("INSERT OR REPLACE INTO signal2 VALUES (?,?,?,?,?)",
                            (device, m.meta.get("time"), m.signal_meta.get("type"),
                             json.dumps(meta), m.samples))
