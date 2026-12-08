package com.powerwizardlabz.sp621estudio

/** SP621E BanlanX v2 command encoder. */
object BanlanXProtocol {
    const val SERVICE_UUID = "0000ffe0-0000-1000-8000-00805f9b34fb"
    const val WRITE_UUID = "0000ffe1-0000-1000-8000-00805f9b34fb"

    fun power(enabled: Boolean) = byteArrayOf(0xA0.toByte(), 0x62, 0x01, if (enabled) 0x01 else 0x00)
    fun effect(id: Int) = byteArrayOf(0xA0.toByte(), 0x63, 0x01, id.toByte())
    fun brightness(value: Int) = byteArrayOf(0xA0.toByte(), 0x66, 0x01, value.coerceIn(0, 255).toByte())
    fun speed(value: Int) = byteArrayOf(0xA0.toByte(), 0x67, 0x01, value.coerceIn(1, 10).toByte())
    fun length(value: Int) = byteArrayOf(0xA0.toByte(), 0x68, 0x01, value.coerceIn(1, 150).toByte())
    fun rgb(red: Int, green: Int, blue: Int, level: Int = 255) = byteArrayOf(
        0xA0.toByte(), 0x69, 0x04, red.coerceIn(0,255).toByte(),
        green.coerceIn(0,255).toByte(), blue.coerceIn(0,255).toByte(), level.coerceIn(0,255).toByte()
    )
    // BanlanX v2 mode/audio controls observed in the UniLED implementation.
    // 0=single effect, 1=auto dynamic, 2=auto sound/music.
    fun lightMode(mode: Int) = byteArrayOf(0xA0.toByte(), 0x6A, 0x01, mode.coerceIn(0, 2).toByte())
    // 0=controller/internal mic, 1=player, 2=external mic.
    fun audioInput(input: Int) = byteArrayOf(0xA0.toByte(), 0x6C, 0x01, input.coerceIn(0, 2).toByte())
    fun musicSensitivity(value: Int) = byteArrayOf(0xA0.toByte(), 0x6B, 0x01, value.coerceIn(1, 16).toByte())
    fun musicEffect(id: Int) = byteArrayOf(0xA0.toByte(), 0x63, 0x01, id.toByte())
    fun chipOrder(index: Int) = byteArrayOf(0xA0.toByte(), 0x64, 0x01, index.coerceIn(0, 5).toByte())
    fun whiteEffect() = effect(0xBF)
    fun whiteBrightness(value: Int) = byteArrayOf(0xA0.toByte(), 0x76, 0x02, value.coerceIn(0, 255).toByte(), 0x00)
    fun queryState() = byteArrayOf(0xA0.toByte(), 0x70, 0x00)

    val musicEffects = listOf(
        0xC9 to "Rhythm Spectrum · Full", 0xCA to "Rhythm Spectrum · Single",
        0xCB to "Rhythm Stars · Full", 0xCC to "Rhythm Stars · Single",
        0xCD to "Energy Gradient", 0xCE to "Energy Single",
        0xCF to "Pulse Gradient", 0xD0 to "Pulse Single",
        0xD1 to "Ejection Forward · Full", 0xD2 to "Ejection Forward · Single",
        0xD3 to "Ejection Backward · Full", 0xD4 to "Ejection Backward · Single",
        0xD5 to "VU Meter · Full", 0xD6 to "VU Meter · Single",
        0xD7 to "Love & Peace", 0xD8 to "Christmas",
        0xD9 to "Heartbeat", 0xDA to "Party"
    )
}
