package com.powerwizardlabz.sp621estudio

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Ink = Color(0xFF090B12)
private val Panel = Color(0xFF171B27)
private val Accent = Color(0xFFFFC857)
private val Muted = Color(0xFF9BA4B5)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { StudioScreen() }
    }
}

@Composable
private fun StudioScreen() {
    var status by remember { mutableStateOf("Not connected") }
    var red by remember { mutableFloatStateOf(255f) }
    var green by remember { mutableFloatStateOf(80f) }
    var blue by remember { mutableFloatStateOf(20f) }
    var brightness by remember { mutableFloatStateOf(220f) }
    var speed by remember { mutableFloatStateOf(5f) }
    var length by remember { mutableFloatStateOf(60f) }
    var effectId by remember { mutableStateOf("190") }
    var power by remember { mutableStateOf(true) }
    val context = androidx.compose.ui.platform.LocalContext.current
    val controller = remember { SpBleController(context) { status = it } }
    val permissions = if (Build.VERSION.SDK_INT >= 31) arrayOf(
        Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT
    ) else arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        if (result.values.all { it }) controller.startScan()
        else status = "Bluetooth permission was not granted"
    }

    MaterialTheme(colorScheme = darkColorScheme(
        background = Ink, surface = Panel, primary = Accent, secondary = Color(0xFF63D6C5),
        onBackground = Color.White, onSurface = Color.White
    )) {
        Surface(modifier = Modifier.fillMaxSize(), color = Ink) {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(horizontal = 18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                contentPadding = PaddingValues(top = 22.dp, bottom = 30.dp)
            ) {
                item {
                    Text("POWER WIZARD LABZ", color = Accent, fontSize = 11.sp, letterSpacing = 2.sp)
                    Text("SP621E Studio", style = MaterialTheme.typography.headlineLarge)
                    Text("Your lights. Your rules.", color = Muted)
                }
                item {
                    Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(22.dp)) {
                        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text("CONTROLLER", color = Muted, fontSize = 11.sp, letterSpacing = 1.5.sp)
                                    Text(status, style = MaterialTheme.typography.titleMedium)
                                }
                                Button(onClick = {
                                    if (permissions.all { androidx.core.content.ContextCompat.checkSelfPermission(context, it) == android.content.pm.PackageManager.PERMISSION_GRANTED }) {
                                        controller.startScan()
                                    } else permissionLauncher.launch(permissions)
                                }) { Text("Scan & connect") }
                            }
                            OutlinedButton(onClick = { controller.disconnect() }, modifier = Modifier.fillMaxWidth()) {
                                Text("Disconnect")
                            }
                            Text("Tip: close BanlanX before connecting; the controller accepts one BLE connection at a time.", color = Muted, fontSize = 12.sp)
                        }
                    }
                }
                item {
                    Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(22.dp)) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("LIGHT CONTROL", style = MaterialTheme.typography.titleLarge)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("Power", modifier = Modifier.weight(1f))
                                Switch(checked = power, onCheckedChange = {
                                    power = it
                                    controller.send(BanlanXProtocol.power(it))
                                })
                            }
                            Box(Modifier.fillMaxWidth().height(74.dp).background(Color(red.toInt(), green.toInt(), blue.toInt()), RoundedCornerShape(16.dp)))
                            ColorSlider("Red", red, { red = it }, Color.Red)
                            ColorSlider("Green", green, { green = it }, Color(0xFF36D879))
                            ColorSlider("Blue", blue, { blue = it }, Color(0xFF4A8DFF))
                            Button(onClick = { controller.send(BanlanXProtocol.rgb(red.toInt(), green.toInt(), blue.toInt(), brightness.toInt())) }, modifier = Modifier.fillMaxWidth()) {
                                Text("Apply colour")
                            }
                            ValueSlider("Brightness", brightness, 0f, 255f, { brightness = it })
                            Button(onClick = { controller.send(BanlanXProtocol.brightness(brightness.toInt())) }, modifier = Modifier.fillMaxWidth()) {
                                Text("Set brightness")
                            }
                        }
                    }
                }
                item {
                    Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(22.dp)) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("BUILT-IN EFFECTS", style = MaterialTheme.typography.titleLarge)
                            Text("Enter an SP621E effect ID (dynamic effects: 01–8E; solid colour: BE).", color = Muted, fontSize = 12.sp)
                            OutlinedTextField(value = effectId, onValueChange = { effectId = it.filter(Char::isDigit).take(3) }, label = { Text("Effect ID (decimal)") }, modifier = Modifier.fillMaxWidth())
                            Button(onClick = { effectId.toIntOrNull()?.let { controller.send(BanlanXProtocol.effect(it)) } }, modifier = Modifier.fillMaxWidth()) {
                                Text("Apply effect")
                            }
                            ValueSlider("Effect speed · 1–10", speed, 1f, 10f, { speed = it })
                            Button(onClick = { controller.send(BanlanXProtocol.speed(speed.toInt())) }, modifier = Modifier.fillMaxWidth()) { Text("Set speed") }
                            ValueSlider("Effect length · 1–150", length, 1f, 150f, { length = it })
                            Button(onClick = { controller.send(BanlanXProtocol.length(length.toInt())) }, modifier = Modifier.fillMaxWidth()) { Text("Set effect length") }
                        }
                    }
                }
                item {
                    Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(22.dp)) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("EFFECT RECIPE STUDIO", style = MaterialTheme.typography.titleLarge)
                            Text("Design and save multi-step lighting recipes with colour, effect, speed and timing. Live custom-pixel streaming is not enabled until the SP621E transport is verified.", color = Muted)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                AssistChip(onClick = { red = 255f; green = 40f; blue = 120f }, label = { Text("Neon") })
                                AssistChip(onClick = { red = 0f; green = 180f; blue = 255f }, label = { Text("Ocean") })
                                AssistChip(onClick = { red = 255f; green = 160f; blue = 20f }, label = { Text("Ember") })
                            }
                            Text("Next milestone: timeline editor, preset storage and verified command scheduling.", color = Accent, fontSize = 12.sp)
                        }
                    }
                }
                item {
                    Text("SP621E Studio 0.1.0 • Independent project by Power Wizard Labz", color = Muted, fontSize = 11.sp)
                }
            }
        }
    }
}

@Composable
private fun ColorSlider(label: String, value: Float, onValue: (Float) -> Unit, tint: Color) {
    Column {
        Row { Text(label, modifier = Modifier.weight(1f)); Text(value.toInt().toString(), color = Muted) }
        Slider(value = value, onValueChange = onValue, valueRange = 0f..255f, colors = SliderDefaults.colors(thumbColor = tint, activeTrackColor = tint))
    }
}

@Composable
private fun ValueSlider(label: String, value: Float, min: Float, max: Float, onValue: (Float) -> Unit) {
    Column {
        Row { Text(label, modifier = Modifier.weight(1f)); Text(value.toInt().toString(), color = Muted) }
        Slider(value = value, onValueChange = onValue, valueRange = min..max)
    }
}
