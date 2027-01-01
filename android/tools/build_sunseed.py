#!/usr/bin/env python3
"""Build the MIT Sunseed cartridge with host LLVM clang."""
from __future__ import annotations

import argparse
import hashlib
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
GROVE = ROOT / "ios" / "Packages" / "Grove"
EXPECTED_SHA1 = "a3a4f2622911c92a6205336ffcbb578005060fe7"


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument(
        "-o",
        "--output",
        type=Path,
        default=ROOT / "android" / "app" / "src" / "main" / "assets" / "Sunseed.gba",
    )
    args = parser.parse_args()
    sys.path.insert(0, str(GROVE))
    from fixture import cartridge  # MIT Grove builder

    rom = cartridge()
    digest = hashlib.sha1(rom).hexdigest()
    if digest != EXPECTED_SHA1:
        raise SystemExit(f"Sunseed revision mismatch: {digest} != {EXPECTED_SHA1}")
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_bytes(rom)
    print(f"{args.output} {digest} {len(rom)} bytes")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
