# SP621E Studio

Power Wizard Labz — an independent Android BLE controller for the BanlanX SP621E.

## Current milestone
- Native Android app foundation (Kotlin + Jetpack Compose + Material 3).
- BLE discovery and GATT connection to the SP621E service (`FFE0`) and write characteristic (`FFE1`).
- Initial BanlanX v2 command encoder based on the public UniLED SP621E implementation.
- Basic power, solid RGB, brightness, effect, speed, and effect-length controls.
- GitHub Actions debug APK build.

## Protocol notes
The SP621E is a BanlanX v2 controller. The known service UUID is `FFE0`; write characteristic `FFE1`. Commands are prefixed `A0` and include power (`62`), effect (`63`), chip order (`64`), RGB (`69`), brightness (`66`), speed (`67`), length (`68`), and state query (`70`).

The first release deliberately does not claim arbitrary per-pixel frame upload: the SP621E protocol reference exposes built-in effect commands, not a verified custom-frame transport. The editor will initially create and preview effect recipes that map to supported controller commands.

## Build
Open in Android Studio or use the `Android Debug APK` GitHub Actions workflow. Android 12+ runtime permissions are requested for BLE scan/connect.

## Safety
This is an independent community project and is not affiliated with BanlanX.

## BLE discovery update
The app scans for all nearby BLE devices and allows manual device selection, with likely SP621E/BanlanX controllers prioritised.


## Bluetooth firmware inspection mode

The diagnostic branch subscribes to all GATT notification/indication endpoints and reads every characteristic that explicitly advertises the READ property. Incoming notification payloads are captured as hexadecimal and printable ASCII in the diagnostic report. The write-only vendor FF02 endpoint is intentionally not probed; no OTA, unlock, flash-write, or erase commands are sent. This can reveal firmware metadata or vendor protocol traffic, but does not imply that raw flash is available over BLE.

PR validation uses the Android debug workflow before merging this diagnostic change.

## Offline firmware research

The `tools/firmware-research/` folder contains a read-only image analyzer and a documented acquisition-safety plan. These tools inspect firmware files on disk only; they do not communicate with the SP621E. The diagnostic connection path is passive by default and no longer sends an automatic BanlanX state-query packet. See `tools/firmware-research/READ_ONLY_EXTRACTION_PLAN.md` for the current limitations, including the reported ST17H66B security-boot behavior.
