# PHY62x2 Read-Only Audit Addendum: Register-Map Compatibility

Date: 2026-12-08
Scope: static documentation/source comparison only. No hardware access.

## New finding: do not transplant register assumptions across chip variants

The PHY6222 v1.5 datasheet's APB0 map labels:
- 0x4000_F000: PWM
- 0x4000_E000: Keyscan
- 0x4000_D000: SPIF controller registers
- 0x4000_C800: Cache

The pvvx THB2 `rdwr_phy62x2.py` source, meanwhile, uses:
- 0x4000_C890 as its “Flash Command Register”
- 0x4000_C894 as its “Flash Address Register”
- 0x4000_C8A0 / 0x4000_C8A4 as flash read-data registers
- 0x4000_C8A8 as its “Flash Command Write Data Register”

It also writes 0x4000_F054, 0x4000_F140, and 0x4000_F144 during `Connect()`.

Those addresses do not line up cleanly with the simplified peripheral labels in the PHY6222 v1.5 map. The 0x4000_C8xx addresses lie inside the datasheet's Cache block, while the datasheet separately labels 0x4000_D000 as the SPIF controller-register block. The 0x4000_Fxxx writes fall in the APB0/PWM address area, but the exact function of these offsets is not established by the high-level map.

This discrepancy is not proof that the pvvx source is wrong: the source targets a family of related parts (PHY62x2 / ST17H66B / TG7100B), and chip revisions or internal register aliases may differ. It is proof that we must not assume the PHY6222 datasheet's map, the pvvx utility's register labels, and the DsignLaser controller's actual silicon are interchangeable.

## Additional official vendor guidance

Phyplus's official support page states that SDK versions are chip-specific and must not be mixed. It identifies SDK 3.x as applicable to PHY6222/PHY6252, while SDK 2.x is for PHY6212.

This reinforces the requirement to identify the exact SoC and revision before interpreting undocumented register offsets or borrowing initialization sequences.

## Consequence for the read-only plan

1. Do not simply remove `FlashUnlock()` and retain the three undocumented writes.
2. Do not assume that 0x4000_C8xx is the same SPIF register block on every compatible-family part.
3. First establish the exact DsignLaser silicon marking/revision and obtain the matching register reference/SDK.
4. Then classify each address against that exact revision and determine whether a memory-window read is already available after ROM boot.
5. If the mapping cannot be verified from documentation, leave the register writes out of any proposed read-only path rather than guessing.

## Updated conclusion

A ROM-monitor `rdreg` memory-read primitive remains a promising candidate in the upstream source. But the exact chip-family mapping and SPIF initialization dependency are still unresolved. There is not yet a verified, safe, read-only sequence for the DsignLaser SP621E.

## References

- PHY6222 Product Specification v1.5, memory map and boot-loader sections: https://www.qhjma.com/template/template184/static/file/phy6222_ble_soc_datasheet_v1.5_20240926.pdf
- pvvx/THB2 `rdwr_phy62x2.py`: https://github.com/pvvx/THB2/blob/master/rdwr_phy62x2.py
- Phyplus official development tools / SDK compatibility page: https://en.phyplusinc.com/support/4.html
- ST17H66 family datasheet search reference: https://device.report/m/03491725473879d8fd7aec47ddb3bc580535fba01a1649b671a1914d3a8bd4b8
