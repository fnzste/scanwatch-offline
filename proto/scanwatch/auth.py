"""Pairing keys and challenge-response (PROTOCOL.md §4)."""
from __future__ import annotations

import hashlib
import json
import os
import secrets
from dataclasses import asdict, dataclass
from pathlib import Path

SECRETS_DIR = Path(__file__).resolve().parents[2] / "secrets"


def challenge_answer(challenge: bytes, mac: str, kl_secret: str) -> bytes:
    """answer = SHA1(challenge || mac_ascii || klSecret_ascii) – app `n6w.f`."""
    return hashlib.sha1(challenge + mac.encode() + kl_secret.encode()).digest()


@dataclass
class PairingKeys:
    address: str          # BLE address used to connect
    mac: str              # MAC string as reported by the watch (ProbeReply.mac)
    account_id: int       # AccountKey.id / TrackerUser.id (u32)
    kl_secret: str        # AccountKey.secret = UserSecret = challenge secret
    adv_key: str          # AdvKey.secret

    @classmethod
    def generate(cls, address: str, mac: str, kl_len: int = 32, adv_len: int = 32) -> "PairingKeys":
        return cls(
            address=address,
            mac=mac,
            account_id=secrets.randbelow(2**31 - 1) + 1,
            kl_secret=secrets.token_hex(kl_len // 2),
            adv_key=secrets.token_hex(adv_len // 2),
        )

    @staticmethod
    def _path(address: str) -> Path:
        return SECRETS_DIR / (address.replace(":", "").lower() + ".json")

    def save(self) -> Path:
        SECRETS_DIR.mkdir(mode=0o700, exist_ok=True)
        path = self._path(self.address)
        tmp = path.with_suffix(".tmp")
        fd = os.open(tmp, os.O_WRONLY | os.O_CREAT | os.O_TRUNC, 0o600)
        with os.fdopen(fd, "w") as f:
            json.dump(asdict(self), f, indent=2)
        tmp.replace(path)
        return path

    @classmethod
    def load(cls, address: str) -> "PairingKeys | None":
        path = cls._path(address)
        if not path.exists():
            return None
        return cls(**json.loads(path.read_text()))
