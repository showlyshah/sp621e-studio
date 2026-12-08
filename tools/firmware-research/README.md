# SP621E offline firmware research tools

These tools perform offline analysis only. They do not access BLE, UART, USB, serial ports, flash programmers, or the controller.

## Analyze an image

\`python3 tools/firmware-research/analyze_sp621e_image.py firmware.bin\`

For a full machine-readable report:

\`python3 tools/firmware-research/analyze_sp621e_image.py firmware.bin --json --output report.json\`

The analyzer reports size, SHA-256, 4-KiB page occupancy and entropy, non-FF ranges, printable strings, known marker strings, and the first 0x200 bytes as little-endian words. The input image is only read, never modified.

## Current reference-image observations

Reference file (not committed): \`SP621E-reference-fullflash.bin\`

- Size: 262,144 bytes (256 KiB)
- SHA-256: \`de33e5e817f5a89d544143248aef83ea376b788c6953f3caea2974915756941b\`
- First and last 32 bytes are all FF.
- 114,746 bytes differ from FF.
- Format strings \`V%d.%d.%d%c\` and \`V%d.%d.%d\` occur at offset \`0x28890\`.
- No obvious literal ST17H66, PHY622, SP621E, Banlan, or firmware strings were found.

These observations describe only this reference file. Entropy and absent strings do not prove encryption. It is not a dump from the user's physical controller.

## Safety boundary

- No guessed BLE commands to FF02.
- Do not treat stock \`rdwr_phy62x2.py\` as read-only: its connection path calls \`FlashUnlock()\`, which sends flash write-enable and status-register-write operations, and also writes peripheral registers.
- Do not infer total physical flash capacity from a 256-KiB image or a JEDEC size field.
- No extraction method is approved yet. Audit reset, boot entry, connect, initialization, and read paths together.
- No flash erase/program, unlock, eFuse write, status-register write, OTA, or firmware update.
