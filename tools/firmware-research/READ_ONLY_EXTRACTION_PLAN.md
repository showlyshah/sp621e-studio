# SP621E firmware acquisition research plan

## Current findings

1. The public PVVX SP621E reference identifies the target family as ST17H66B / PHY6222-compatible and provides a 256-KiB reference image.
2. A separate SP621E-specific report in the PVVX project documents an ST17H66B sample with revision \`01124485 6222M005\`. Its flash ID reported 256 KiB, but the project maintainer later concluded the physical flash total was 512 KiB. JEDEC-reported size and total addressable storage can therefore differ on this variant.
3. The same discussion reports Security Boot = 1, eFuse lock status, and that the original firmware is encrypted/signed and the ROM boots only the authenticated original image. This is evidence about that documented sample, not confirmation of the user's individual controller.
4. The user's GATT diagnostic found vendor service \`5833FF01-9B8B-5191-6142-22A4536EF123\`, with write-only FF02 and notify FF03. FF03 produced no notifications; standard Device Information service 180A was absent. No BLE firmware-read command is known.
5. The BanlanX status query is not a firmware-read mechanism. This research branch removes the app's automatic query on connection. Manual lighting controls remain available as separate user-initiated actions.

## Why the stock reader is not accepted as read-only

The commonly referenced \`rdwr_phy62x2.py\` utility's connection path does more than passive reads. Its \`Connect()\` sequence resets/enters the ROM interface, reads revision/flash information, calls \`FlashUnlock()\`, and performs peripheral-register writes. \`FlashUnlock()\` calls \`wr_flash_cmd(6)\` (write enable) and \`wr_flash_cmd(1, 0, 1)\` (write status register). A later read operation does not make the whole session read-only.

Any replacement reader must be audited end-to-end, not just at the final memory-copy function.

## Work before PCB inspection

- Analyze public/reference images offline.
- Compare reference-image hashes and structure across SP621E releases.
- Review datasheets, ROM boot documentation, and public source.
- Statically audit candidate tools for serial writes, flash write-enable/status writes, erase/program paths, eFuse writes, and peripheral writes.
- Keep memory-map hypotheses and confidence levels documented.
- Treat BLE firmware-read support as unknown until documented or independently demonstrated.

## Hardware-dependent work deferred

After the PCB is photographed and the main chip marking confirmed:

1. Verify exact SoC marking and board revision.
2. Trace candidate UART0/UART1, TM/boot-mode, reset, ground, and supply pads. Do not copy development-board pin numbers onto the SP621E PCB without trace/continuity evidence.
3. Establish voltage levels and safe power arrangement before attaching an adapter.
4. Confirm ROM revision, flash ID, total addressable capacity, security-boot state, and eFuse read-lock state using a reviewed method.
5. Only consider a read session if every initialization step is proven not to write flash, flash status registers, eFuse, or unrelated peripheral registers.
6. If reads are possible, acquire two independent images and compare hashes and byte-level differences. Explain changing settings/log regions rather than silently normalizing them.

## Future reader acceptance criteria

- Documented boot-entry/reset sequence for this board revision.
- Source-reviewed command sequence with every transmit operation enumerated.
- No flash write-enable, status-register write, erase, program, eFuse write, OTA, or unlock operation.
- Independently justified read range and capacity.
- Output includes raw bytes, length, SHA-256, tool version, chip revision, and read errors.
- Two independent reads compared; unexplained differences fail validation.
- If returned contents are encrypted/authenticated, preserve the raw image and report that fact. No bypass or modification is in scope.

## Conclusion

A UART ROM interface is plausible, but no strictly read-only extraction procedure is verified for the user's exact board. Security-boot behavior reported for an SP621E sample may mean readable flash contents are encrypted/authenticated and not directly usable as plaintext firmware. This remains unconfirmed for the user's unit. No commands are to be sent to the controller during this work.
