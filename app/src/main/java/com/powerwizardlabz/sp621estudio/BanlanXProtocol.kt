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
    fun queryState() = byteArrayOf(0xA0.toByte(), 0x70, 0x00)
}
