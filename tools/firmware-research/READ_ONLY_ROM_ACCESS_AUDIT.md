# PHY62x2 / ST17H66B Read-Only ROM Access Audit

Date: 2026-12-08
Scope: static source and public-documentation analysis only.

## Safety boundary

This audit is offline. It does not connect to a device, transmit BLE/UART/SPI traffic, reset hardware, change pins, write registers, enable flash writes, unlock protection, erase, program, or alter firmware. Do not run the upstream utility as-is for a read-only dump.

## Executive result

A potential read-only *memory inspection* path exists in the public PHY62x2 utility, but a complete read-only extraction procedure is **not yet established**.

The key distinction is:
- The utility's `ReadAllFlash()` loop obtains each 32-bit word through `read_reg(address)`.
- `read_reg()` sends the ROM monitor text command `rdreg%08x` and parses a returned 32-bit value.
- However, the standard `Connect()` path performs several writes before the read loop. Therefore `rf` is not read-only as a complete operation.

## Source-level call graph (pvvx/THB2, rdwr_phy62x2.py)

```
main()
  -> phyflasher(...)
  -> Connect()
       -> RTS/DTR reset/TM transitions
       -> send UXTDWU handshake
       -> ReadRevision()          [monitor command/read response]
       -> FlashUnlock()            [FLASH WRITE ENABLE + WRITE STATUS]
       -> write_reg(0x4000f054, 0)
       -> write_reg(0x4000f140, 0)
       -> write_reg(0x4000f144, 0)
       -> SetBaud()
  -> ReadAllFlash()
       -> repeated read_reg(0x11000000 + offset)
            -> sends rdreg<address>
            -> receives 32-bit register/memory value
```

### Operations classified

| Operation | Source behaviour | Classification |
|---|---|---|
| RTS/DTR transitions | Drives reset/TM control lines | Hardware state change; not a memory write, but not passive |
| `UXTDWU` | Enters the monitor/command prompt | Boot-mode transition |
| `ReadRevision()` | Sends `rdrev+ ` and parses returned chip/flash identifier | Read-like query |
| `FlashUnlock()` | `wr_flash_cmd(6)` then `wr_flash_cmd(1, 0, 1)` | **Flash write-enable and status-register write** |
| Three `write_reg()` calls | Writes peripheral register addresses 0x4000f054, 0x4000f140, 0x4000f144 | **Register writes; purpose/necessity not proven** |
| `SetBaud()` | Sends UART baud-change command and changes host UART rate | Interface configuration change |
| `read_reg()` | Sends `rdreg%08x`, parses a 32-bit response | Memory/register read request |
| `ReadAllFlash()` | Reads sequential 32-bit words from 0x11000000 | Read loop, conditional on access being enabled |

Important detail: the low-level `wr_flash_cmd()` helper is not a passive SPI read helper. It writes the SPIF controller's data/address/command registers when invoked with write-data/address parameters. The `FlashUnlock()` path invokes flash command 0x06 (Write Enable) and command 0x01 (Write Status Register).

## What the PHY6222 specification establishes

The PHY6222 v1.5 product specification states:
- Flash capacity is configurable from 128 KiB to 8 MiB.
- Flash supports 1-wire, 2-wire, and 4-wire reads; 2-wire is the default.
- The documented memory map includes a flash window at 0x11000000.
- The ROM contains a boot loader, protocol stack, common peripheral drivers, and ATE AT command support.
- The boot flow diagram includes an “Enable SPIF” stage before flash validation.
- If flash is invalid, the ROM boot flow can enter a programming path that receives RAM-run code over UART or SPI and then writes flash.

The public specification does **not** document a dedicated UART “read flash” command, nor does it state that the `rdreg` monitor command can access flash before the SPIF controller has been initialized. It also does not document the three pvvx register writes above.

## Read-only hypothesis and unresolved dependency

The strongest candidate is to use the monitor's memory-read primitive against the memory-mapped flash window, while omitting every write in the normal pvvx `Connect()` path.

This is only a hypothesis. Two major unknowns prevent calling it a safe procedure:
1. **SPIF readiness:** the datasheet's boot flow explicitly includes enabling SPIF. We do not yet know whether the boot monitor has already enabled it before presenting the command prompt, or whether pvvx's initialization writes are required for the flash window to return valid data.
2. **Register-write purpose:** the three writes at 0x4000f054, 0x4000f140, and 0x4000f144 are undocumented in the source comments. They cannot be assumed harmless or unnecessary without register-level documentation or ROM disassembly.

The Flash Write Enable / Status Register sequence appears unnecessary *in principle* for a read-only memory-mapped read, but removing it from the flow has not been validated on the exact target. Do not treat this as an executable recipe.

## Capacity and image interpretation

- PHY6222 family documentation permits a wide range of external flash sizes; do not infer the user's exact capacity from the family name.
- The pvvx code obtains a flash-size value from its revision/flash ID parsing. That parsing must be verified against the exact silicon revision and exact external flash.
- The previously analyzed 256 KiB PVVX sample image is a reference image, not a dump from the DsignLaser controller.
- A raw read may contain encrypted, authenticated, compressed, sparse, or otherwise vendor-specific content. High entropy alone does not prove encryption.

## What would be required before a future hardware-stage read

No hardware-stage work is authorized by this audit. If the user later explicitly approves hardware inspection, first identify the exact SoC marking, board revision, flash package/marking, and test-pad mapping from clear PCB photographs. Then require a separately reviewed transport implementation whose complete transmit/register-write list is auditable.

Acceptance criteria for any future read-only implementation:
- No flash Write Enable, Write Status Register, erase, program, eFuse write, protection unlock, OTA, or undocumented register writes.
- No assumption that generic development-board UART pins map to the DsignLaser PCB.
- Only documented/justified read operations after the chip is identified.
- Explicitly bounded address range based on independently established flash capacity.
- Save raw bytes, byte count, SHA-256, tool revision, chip/flash identification, and read errors.
- Perform two independent reads and compare hashes/bytes.
- Preserve raw data even if it is encrypted or not immediately parseable.

## References

- pvvx/THB2 `rdwr_phy62x2.py`: https://github.com/pvvx/THB2/blob/master/rdwr_phy62x2.py
- PHY6222 Product Specification v1.5 (memory/flash and boot-loader sections): https://www.qhjma.com/template/template184/static/file/phy6222_ble_soc_datasheet_v1.5_20240926.pdf
- Tuya PHY6222 platform page (development-board UART assignment only; not a DsignLaser pinout): https://developer.tuya.com/en/docs/iot-device-dev/bluetooth_platform_ble_phy6222?id=Kcnreamkf9r1a
