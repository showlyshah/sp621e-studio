#!/usr/bin/env python3
"""Read-only offline analyzer for SP621E/PHY62x2 firmware image files.

Only the supplied local file is opened. No BLE, UART, USB, serial, or hardware
interfaces are imported or accessed.
"""
from __future__ import annotations
import argparse
import hashlib
import json
import math
import re
from collections import Counter
from pathlib import Path

PAGE = 4096
MARKERS = (rb"V%d\.%d\.%d%c", rb"V%d\.%d\.%d", rb"ST17H66",
           rb"PHY622", rb"SP621E", rb"Banlan", rb"firmware", rb"version", rb"boot")


def entropy(data: bytes) -> float:
    if not data:
        return 0.0
    counts = Counter(data)
    return -sum((n / len(data)) * math.log2(n / len(data)) for n in counts.values())


def ranges(data: bytes, fill: int = 0xFF) -> list[dict[str, int]]:
    result, start, count = [], None, 0
    for offset, value in enumerate(data):
        if value != fill:
            if start is None:
                start = offset
            count += 1
        elif start is not None:
            result.append({"start": start, "end": offset - 1, "non_fill_bytes": count})
            start, count = None, 0
    if start is not None:
        result.append({"start": start, "end": len(data) - 1, "non_fill_bytes": count})
    return result


def analyze(path: Path) -> dict:
    data = path.read_bytes()
    pages = []
    for offset in range(0, len(data), PAGE):
        chunk = data[offset:offset + PAGE]
        pages.append({
            "start": offset, "end": offset + len(chunk) - 1,
            "non_ff_bytes": sum(b != 0xFF for b in chunk),
            "zero_bytes": chunk.count(0),
            "entropy_bits_per_byte": round(entropy(chunk), 4),
        })
    strings = [{"offset": m.start(), "text": m.group().decode("ascii", "replace")}
               for m in re.finditer(rb"[\x20-\x7e]{5,}", data)]
    markers = []
    for pattern in MARKERS:
        markers.extend({"offset": m.start(), "pattern": pattern.decode("ascii"),
                        "match": m.group().decode("ascii", "replace")}
                       for m in re.finditer(pattern, data, re.IGNORECASE))
    words = []
    for offset in range(0, min(len(data), 0x200), 4):
        value = int.from_bytes(data[offset:offset + 4], "little")
        if value not in (0, 0xFFFFFFFF):
            words.append({"offset": offset, "value": value})
    return {
        "file": path.name, "size_bytes": len(data), "size_kib": round(len(data) / 1024, 2),
        "sha256": hashlib.sha256(data).hexdigest(),
        "first_32_bytes_hex": data[:32].hex(" ").upper(),
        "last_32_bytes_hex": data[-32:].hex(" ").upper() if data else "",
        "non_ff_bytes": sum(b != 0xFF for b in data),
        "non_zero_bytes": sum(b != 0 for b in data),
        "non_ff_ranges": ranges(data), "pages_4k": pages,
        "known_marker_hits": markers, "ascii_strings": strings,
        "first_0x200_non_erased_words_le": words,
        "warnings": [
            "Offline file analysis only; no controller or hardware interface is accessed.",
            "A 256-KiB image does not prove the physical chip has only 256 KiB of flash.",
            "High entropy is not proof of encryption; compressed/random-looking assets can also have high entropy.",
            "A public reference image is not a dump from the user's physical controller.",
        ],
    }


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("image", type=Path)
    parser.add_argument("--json", action="store_true", help="emit complete JSON report")
    parser.add_argument("--output", type=Path, help="also save report; input is never modified")
    args = parser.parse_args()
    if not args.image.is_file():
        parser.error(f"file not found: {args.image}")
    report = analyze(args.image)
    if args.json:
        output = json.dumps(report, indent=2) + "\n"
    else:
        lines = [
            "SP621E OFFLINE FIRMWARE IMAGE REPORT",
            f"File: {report['file']}",
            f"Size: {report['size_bytes']} bytes ({report['size_kib']} KiB)",
            f"SHA-256: {report['sha256']}",
            f"First 32 bytes: {report['first_32_bytes_hex']}",
            f"Last 32 bytes:  {report['last_32_bytes_hex']}",
            f"Bytes != FF: {report['non_ff_bytes']}",
            "", "NON-FF RANGES",
        ]
        lines += [f"0x{r['start']:06X}-0x{r['end']:06X}  count={r['non_fill_bytes']}"
                  for r in report["non_ff_ranges"]]
        lines += ["", "4-KiB PAGE SUMMARY", "Offset       non-FF  entropy"]
        lines += [f"0x{p['start']:06X}-0x{p['end']:06X}  {p['non_ff_bytes']:6d}  {p['entropy_bits_per_byte']:.4f}"
                  for p in report["pages_4k"]]
        lines += ["", "KNOWN MARKERS"]
        lines += [f"0x{m['offset']:06X}: {m['match']!r}" for m in report["known_marker_hits"]]
        lines += ["", "ASCII STRINGS (first 120)"]
        lines += [f"0x{s['offset']:06X}: {s['text']}" for s in report["ascii_strings"][:120]]
        lines += ["", "WARNINGS"] + [f"- {w}" for w in report["warnings"]]
        output = "\n".join(lines) + "\n"
    print(output, end="")
    if args.output:
        args.output.write_text(output, encoding="utf-8")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
