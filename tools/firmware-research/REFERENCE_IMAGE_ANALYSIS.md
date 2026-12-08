# Analysis of the public SP621E reference image

**Input:** `SP621E-reference-fullflash.bin`  
**Length:** 262,144 bytes (0x40000; 256 KiB)  
**SHA-256:** `de33e5e817f5a89d544143248aef83ea376b788c6953f3caea2974915756941b`

This is the PVVX public reference image previously supplied in the project conversation. It is **not** a physical read from the user's DsignLaser controller.

## Observed layout

The file begins and ends with erased-value bytes (`FF`). Exactly 114,746 bytes differ from `FF`. At 4-KiB page granularity, the broad pattern is:

| Offset range | Observation |
|---|---|
| `0x00000–0x00FFF` | Entire page is FF |
| `0x01000–0x04FFF` | Sparse non-FF data; low page entropy |
| `0x05000–0x09FFF` | Dense data; entropy approximately 7.73–7.96 bits/byte |
| `0x0A000–0x10FFF` | Dense data; entropy approximately 5.32–6.72 bits/byte |
| `0x11000–0x16FFF` | Dense data; entropy approximately 7.94–7.96 bits/byte |
| `0x17000–0x17FFF` | Sparse data |
| `0x18000–0x1FFFF` | Entire range is FF |
| `0x20000–0x2AFFF` | Dense data, with lower-density final page |
| `0x2B000–0x3BFFF` | Entire range is FF |
| `0x3C000–0x3CFFF` | Sparse data (49 non-FF bytes) |
| `0x3D000–0x3FFFF` | Entire range is FF |

## String findings

Two version-format strings occur at `0x28890`:

- `V%d.%d.%d%c`
- `V%d.%d.%d`

No obvious literal strings matching `ST17H66`, `PHY622`, `SP621E`, `Banlan`, or `firmware` were found by the simple ASCII scan. This does not mean those identifiers are absent in encoded, compressed, encrypted, or non-ASCII form.

## Interpretation limits

The high-entropy sections may be compressed, encrypted, packed assets, or other binary structures. Entropy alone cannot distinguish these. The blank ranges may be unused flash, omitted regions, or padding in this reference image.

Most importantly, this 256-KiB file must not be treated as proof that the physical SP621E has only 256 KiB total flash. The PVVX SP621E-specific discussion documents a sample where the JEDEC identification reported 256 KiB while the maintainer later determined 512 KiB total storage. That same sample reported security boot and authenticated/encrypted original firmware. The exact configuration of the user's unit remains unconfirmed.

## Reproduce

Run:

```bash
python3 tools/firmware-research/analyze_sp621e_image.py SP621E-reference-fullflash.bin
python3 tools/firmware-research/analyze_sp621e_image.py SP621E-reference-fullflash.bin --json --output report.json
```

The analyzer reads the image file only. It does not communicate with hardware.
