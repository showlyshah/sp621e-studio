# SP621E Target Silicon Identification: Evidence Matrix

Date: 2026-12-08
Scope: offline public-source investigation. No device interaction.

## Objective

Identify which published silicon documentation can safely be applied to the DsignLaser SP621E controller before interpreting ROM/flash register addresses.

## What is known about this user's controller

The user's BLE diagnostic reports:
- Advertising/device label: DsignLaser SP621E
- GATT vendor service: 5833ff01-9b8b-5191-6142-22a4536ef123
- BanlanX service: FFE0 / FFE1
- No Device Information service 0x180A and no firmware revision characteristic 0x2A26.
- Generic Access device name characteristic 0x2A00 reads empty.

These BLE facts do not identify the MCU package or silicon revision. The product name and BLE service UUIDs are not a substitute for a chip marking.

## Public evidence specific to SP621E

The PVVX SP621E reference project and its documented sample identify an ST17H66B / PHY6222-compatible target. In a February 2025 discussion, the maintainer reported an SP621E sample with:
- ROM revision response: `01124485 6222M005`
- Flash ID reported by ROM: `0x1124485`
- Reported JEDEC ID: `0x854412`
- Flash-size byte interpreted as 256 KiB
- Security Boot: enabled
- eFuse lock status: `0x0000000e`

The same discussion explains that one sample had 512 KiB physical flash while the ROM-reported flash ID suggested 256 KiB, and that the ROM's SPIFS configuration affected which half was active. The maintainer also stated that original firmware was encrypted/signed and that ROM validated signatures/hashes.

**These values describe the maintainer's sample, not the user's DsignLaser unit.** They must not be hard-coded or presumed for the target controller.

## Variant and documentation comparison

| Candidate documentation | Public evidence | Applicability to user's SP621E |
|---|---|---|
| PHY6222 product specification | Related family specification; ROM, flash, and memory map information | Useful family background only |
| ST17H66 / ST17H66B | PVVX SP621E sample and ST17H66B reports use ROM revision strings containing `6222M005` | Strong candidate family, but exact target chip not confirmed |
| ST17H66T | Separate Lenze datasheet; separate memory map and TSSOP16 package description | Do not apply unless package marking identifies H66T |
| ST17H65 | Separate Lenze datasheet and peripheral map | Do not assume same register layout |
| ST17H65BF / ST17H78 / other ST17Hxx | Separate product-family datasheets and SDKs | Not interchangeable without exact identification |

Lenze's current development-document catalogue lists ST17H66 v1.5 (2026-08-20) separately from ST17H66T v1.0, ST17H65, ST17H76T, ST17H68T, and other family parts. This reinforces that the family names represent distinct datasheet targets.

## Important register-map warning

The ST17H66T datasheet's memory map places its flash remap window at 0x1100_0000–0x1108_0000 and SPIF at 0x1108_0000–0x1108_1000, while its APB0 map labels 0x4000_D000–0x4000_C000 as reserved.

The ST17H65 datasheet has a different memory map presentation and labels 0x4000_D000 as SPIF controller registers and 0x4000_C800 as cache.

The upstream pvvx utility calls 0x4000_C890 / 0x4000_C894 / 0x4000_C8A0 / 0x4000_C8A4 / 0x4000_C8A8 flash-command/cache-related registers. This cannot be reconciled confidently from the ST17H66T or ST17H65 documents alone. We need the exact ST17H66 / ST17H66B register map and matching silicon revision before deciding what any address does.

Do not use the ST17H66T or ST17H65 map to infer the SP621E's register functions.

## What we can infer from the current BLE diagnostic

Nothing in the user's GATT report exposes:
- SoC manufacturer or part number
- ROM revision
- external flash JEDEC ID
- physical flash capacity
- security boot state
- eFuse lock state

The GATT services and empty 2A00 value do not reveal those details.

## Exact evidence still needed

To identify the silicon without sending commands:
1. Clear, focused photo of the controller PCB component side.
2. Close-up macro photo of the largest MCU/SoC package marking.
3. Photo of any separate external flash package and its marking, if present.
4. PCB silkscreen/revision text, if visible.

Do not infer UART pins from generic PHY6222/ST17H66 development-board diagrams. A DsignLaser PCB may route different pads or use a different package.

## Current decision

**Target silicon remains unconfirmed.** ST17H66B / PHY6222-compatible is the leading public-reference hypothesis because PVVX explicitly documents an SP621E sample, but it is not yet a verified identification of the user's unit.

No read-only ROM extraction sequence is approved or documented yet. No BLE writes, UART commands, reset transitions, flash commands, eFuse access, unlocks, or firmware modifications were performed.

## References

- Lenze development documentation catalogue (lists ST17H66 v1.5 separately from ST17H66T and other variants): https://www.lenzetech.com/developDoc
- Lenze ST17H66T datasheet v1.0: https://www.lenzetech.com/public/store/pdf/jsggs/ST17H66T_BLE_SoC_Datasheet_v1.0_202403.pdf
- Lenze ST17H65 datasheet v1.1.4: https://lenzetech.com/public/store/pdf/jsggs/ST17H65_BLE_SoC_Datasheet_v1.1.4.pdf
- PVVX THB2 issue #94, ST17H66B sample and SP621E discussion: https://github.com/pvvx/THB2/issues/94
- PVVX THB2 reader source: https://github.com/pvvx/THB2/blob/master/rdwr_phy62x2.py
- PHY6222 product specification v1.5: https://www.qhjma.com/template/template184/static/file/phy6222_ble_soc_datasheet_v1.5_20240926.pdf
