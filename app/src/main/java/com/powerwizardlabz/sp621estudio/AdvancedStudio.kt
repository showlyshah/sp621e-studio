package com.powerwizardlabz.sp621estudio

import android.media.MediaPlayer
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private data class RecipeStep(val effectId: Int, val seconds: Int, val speed: Int, val red: Int, val green: Int, val blue: Int)

@Composable
fun MusicAndRecipeStudio(controller: SpBleController) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember { context.getSharedPreferences("sp621e_recipe_studio", android.content.Context.MODE_PRIVATE) }
    val steps = remember {
        mutableStateListOf<RecipeStep>().apply {
            val saved = prefs.getString("steps", "").orEmpty()
            saved.split("|").filter { it.contains(",") }.forEach { token ->
                val parts = token.split(",")
                val id = parts.getOrNull(0)?.toIntOrNull()
                val seconds = parts.getOrNull(1)?.toIntOrNull()
                if (id != null && seconds != null) add(RecipeStep(
                    id.coerceIn(1, 190), seconds.coerceIn(1, 120),
                    parts.getOrNull(2)?.toIntOrNull()?.coerceIn(1, 10) ?: 5,
                    parts.getOrNull(3)?.toIntOrNull()?.coerceIn(0, 255) ?: 255,
                    parts.getOrNull(4)?.toIntOrNull()?.coerceIn(0, 255) ?: 80,
                    parts.getOrNull(5)?.toIntOrNull()?.coerceIn(0, 255) ?: 20
                ))
            }
        }
    }
    var selectedEffect by remember { mutableIntStateOf(1) }
    var selectedMusicEffect by remember { mutableIntStateOf(0xC9) }
    var stepSeconds by remember { mutableFloatStateOf(5f) }
    var recipeSpeed by remember { mutableFloatStateOf(5f) }
    var recipeRed by remember { mutableFloatStateOf(255f) }
    var recipeGreen by remember { mutableFloatStateOf(80f) }
    var recipeBlue by remember { mutableFloatStateOf(20f) }
    var sensitivity by remember { mutableFloatStateOf(8f) }
    var musicLength by remember { mutableFloatStateOf(60f) }
    var audioInput by remember { mutableIntStateOf(2) }
    var playerUri by remember { mutableStateOf<Uri?>(null) }
    var playerStatus by remember { mutableStateOf("Choose a local audio file to test Player input.") }
    var playing by remember { mutableStateOf(false) }
    var runStatus by remember { mutableStateOf("No recipe running") }
    var recipeJob by remember { mutableStateOf<Job?>(null) }
    val mediaPlayer = remember { MediaPlayer() }
    DisposableEffect(Unit) {
        onDispose {
            recipeJob?.cancel()
            try { mediaPlayer.stop() } catch (_: Exception) {}
            mediaPlayer.release()
        }
    }
    val audioPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            playerUri = uri
            playerStatus = "Audio selected • tap Play, then select Player input on the controller"
            try {
                context.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (_: Exception) {}
        }
    }

    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF171B27)), shape = RoundedCornerShape(22.dp)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("MUSIC REACTIVE STUDIO", color = Color(0xFFFFC857), fontSize = 11.sp, letterSpacing = 1.5.sp)
            Text("18 controller music effects", style = MaterialTheme.typography.titleLarge)
            Text("Select a music pattern, then choose the sound input. SP621E firmware variants differ: the official manual lists phone-mic/player sync, while the generic BanlanX v2 profile labels input 0 as internal mic and input 2 as external mic. Test the input that matches your unit.", color = Color(0xFF9BA4B5), fontSize = 12.sp)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(vertical = 4.dp)) {
                items(BanlanXProtocol.musicEffects) { item ->
                    val selected = selectedMusicEffect == item.first
                    FilterChip(
                        selected = selected,
                        onClick = {
                            selectedMusicEffect = item.first
                            controller.send(BanlanXProtocol.lightMode(2))
                            controller.send(BanlanXProtocol.musicEffect(selectedMusicEffect))
                            controller.send(BanlanXProtocol.musicSensitivity(sensitivity.toInt()))
                            controller.send(BanlanXProtocol.length(musicLength.toInt()))
                        },
                        label = { Text(item.second, fontSize = 11.sp) }
                    )
                }
            }
            Text("AUDIO INPUT", color = Color(0xFF9BA4B5), fontSize = 11.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Button(onClick = {
                    audioInput = 2
                    controller.send(BanlanXProtocol.lightMode(2))
                    controller.send(BanlanXProtocol.audioInput(2))
                    controller.send(BanlanXProtocol.musicEffect(selectedMusicEffect))
                }, modifier = Modifier.weight(1f)) { Text("Phone mic") }
                OutlinedButton(onClick = {
                    audioInput = 1
                    controller.send(BanlanXProtocol.lightMode(2))
                    controller.send(BanlanXProtocol.audioInput(1))
                    controller.send(BanlanXProtocol.musicEffect(selectedMusicEffect))
                }, modifier = Modifier.weight(1f)) { Text("Player") }
            }
            OutlinedButton(onClick = {
                audioInput = 0
                controller.send(BanlanXProtocol.lightMode(2))
                controller.send(BanlanXProtocol.audioInput(0))
                controller.send(BanlanXProtocol.musicEffect(selectedEffect))
            }, modifier = Modifier.fillMaxWidth()) { Text("Probe internal-mic input (may not exist on SP621E)") }
            Text(when (audioInput) { 0 -> "Selected input: internal mic (firmware value 0)"; 1 -> "Selected input: Player (firmware value 1)"; else -> "Selected input: phone/external mic path (firmware value 2)" }, color = Color(0xFF9BA4B5), fontSize = 11.sp)
            Text("Live-only mode: no voice recording is saved. This control selects the controller input; direct Android microphone PCM streaming still needs protocol verification.", color = Color(0xFF9BA4B5), fontSize = 11.sp)
            ValueSlider("Music sensitivity", sensitivity, 1f, 16f) { sensitivity = it }
            Button(onClick = { controller.send(BanlanXProtocol.musicSensitivity(sensitivity.toInt())) }, modifier = Modifier.fillMaxWidth()) { Text("Apply sensitivity") }
            ValueSlider("Music effect length", musicLength, 1f, 150f) { musicLength = it }
            Button(onClick = { controller.send(BanlanXProtocol.length(musicLength.toInt())) }, modifier = Modifier.fillMaxWidth()) { Text("Apply music length") }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { controller.send(BanlanXProtocol.lightMode(1)) }, modifier = Modifier.weight(1f)) { Text("Auto dynamic cycle") }
                OutlinedButton(onClick = { controller.send(BanlanXProtocol.queryState()) }, modifier = Modifier.weight(1f)) { Text("Refresh controller status") }
            }
            Text("RGB CHIP ORDER", color = Color(0xFF9BA4B5), fontSize = 11.sp)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("RGB", "RBG", "GRB", "GBR", "BRG", "BGR").forEachIndexed { index, name ->
                    AssistChip(onClick = { controller.send(BanlanXProtocol.chipOrder(index)) }, label = { Text(name) })
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { controller.send(BanlanXProtocol.whiteEffect()) }, modifier = Modifier.weight(1f)) { Text("White effect") }
                OutlinedButton(onClick = { controller.send(BanlanXProtocol.whiteBrightness(255)) }, modifier = Modifier.weight(1f)) { Text("White level 100%") }
            }

            HorizontalDivider(color = Color(0xFF394255))
            Text("LOCAL MUSIC PLAYER", style = MaterialTheme.typography.titleMedium)
            Text("This plays audio on the phone and selects the controller's Player input. Actual phone-to-controller audio streaming is firmware/protocol-dependent and is not assumed to work until tested.", color = Color(0xFF9BA4B5), fontSize = 12.sp)
            OutlinedButton(onClick = { audioPicker.launch(arrayOf("audio/*")) }, modifier = Modifier.fillMaxWidth()) { Text("Choose audio file") }
            Text(playerStatus, color = Color(0xFF9BA4B5), fontSize = 11.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(enabled = playerUri != null, onClick = {
                    try {
                        mediaPlayer.reset()
                        mediaPlayer.setDataSource(context, playerUri!!)
                        mediaPlayer.setOnPreparedListener {
                            it.start()
                            playing = true
                            playerStatus = "Playing locally • controller Player input selected"
                            controller.send(BanlanXProtocol.lightMode(2))
                            controller.send(BanlanXProtocol.audioInput(1))
                            controller.send(BanlanXProtocol.musicEffect(selectedEffect))
                        }
                        mediaPlayer.setOnCompletionListener { playing = false; playerStatus = "Playback complete" }
                        mediaPlayer.setOnErrorListener { _, what, extra ->
                            playing = false
                            playerStatus = "Player error: $what / $extra"
                            true
                        }
                        playerStatus = "Preparing audio…"
                        mediaPlayer.prepareAsync()
                    } catch (e: Exception) { playerStatus = "Could not play file: ${e.message}" }
                }, modifier = Modifier.weight(1f)) { Text("Play") }
                OutlinedButton(enabled = playing, onClick = {
                    try { mediaPlayer.pause() } catch (_: Exception) {}
                    playing = false
                    playerStatus = "Paused"
                }, modifier = Modifier.weight(1f)) { Text("Pause") }
                OutlinedButton(onClick = {
                    try { mediaPlayer.stop() } catch (_: Exception) {}
                    playing = false
                    playerStatus = "Stopped"
                }, modifier = Modifier.weight(1f)) { Text("Stop") }
            }

            HorizontalDivider(color = Color(0xFF394255))
            Text("EFFECT RECIPE STUDIO", style = MaterialTheme.typography.titleLarge)
            Text("Build a timed sequence from effects already stored in the controller. Recipes are saved on this phone and replayed as ordinary SP621E commands.", color = Color(0xFF9BA4B5), fontSize = 12.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                OutlinedButton(onClick = { selectedEffect = (selectedEffect - 1).coerceAtLeast(1) }) { Text("−") }
                Text("Effect #$selectedEffect", modifier = Modifier.weight(1f))
                OutlinedButton(onClick = { selectedEffect = (selectedEffect + 1).coerceAtMost(142) }) { Text("+") }
            }
            OutlinedButton(onClick = { selectedEffect = 190 }, modifier = Modifier.fillMaxWidth()) { Text("Use solid-colour step") }
            ValueSlider("Step duration (seconds)", stepSeconds, 1f, 120f) { stepSeconds = it }
            ValueSlider("Step speed", recipeSpeed, 1f, 10f) { recipeSpeed = it }
            Text("Solid-colour step colour", color = Color(0xFF9BA4B5), fontSize = 11.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AssistChip(onClick = { recipeRed = 255f; recipeGreen = 40f; recipeBlue = 120f }, label = { Text("Neon") })
                AssistChip(onClick = { recipeRed = 0f; recipeGreen = 180f; recipeBlue = 255f }, label = { Text("Ocean") })
                AssistChip(onClick = { recipeRed = 255f; recipeGreen = 160f; recipeBlue = 20f }, label = { Text("Ember") })
            }
            Button(onClick = { steps.add(RecipeStep(selectedEffect, stepSeconds.toInt(), recipeSpeed.toInt(), recipeRed.toInt(), recipeGreen.toInt(), recipeBlue.toInt())) }, modifier = Modifier.fillMaxWidth()) { Text("Add step to recipe") }
            if (steps.isEmpty()) {
                Text("Your recipe is empty. Add one or more effect steps above.", color = Color(0xFF9BA4B5), fontSize = 12.sp)
            } else {
                steps.forEachIndexed { index, step ->
                    Row(
                        Modifier.fillMaxWidth().background(Color(0xFF222A39), RoundedCornerShape(12.dp)).padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                    ) {
                        Text("${index + 1}. Effect ${step.effectId} • ${step.seconds}s • speed ${step.speed}" + if (step.effectId == 190) " • RGB ${step.red}/${step.green}/${step.blue}" else "", modifier = Modifier.weight(1f), fontSize = 12.sp)
                        TextButton(onClick = { steps.removeAt(index) }) { Text("Remove") }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        prefs.edit().putString("steps", steps.joinToString("|") { "${it.effectId},${it.seconds},${it.speed},${it.red},${it.green},${it.blue}" }).apply()
                        runStatus = "Recipe saved on this phone"
                    }, modifier = Modifier.weight(1f)) { Text("Save recipe") }
                    Button(onClick = {
                        recipeJob?.cancel()
                        recipeJob = scope.launch {
                            runStatus = "Playing recipe…"
                            for (step in steps.toList()) {
                                controller.send(BanlanXProtocol.lightMode(0))
                                controller.send(BanlanXProtocol.effect(step.effectId))
                                controller.send(BanlanXProtocol.speed(step.speed))
                                if (step.effectId == 190) {
                                    controller.send(BanlanXProtocol.rgb(step.red, step.green, step.blue, 255))
                                }
                                delay(step.seconds * 1000L)
                            }
                            runStatus = "Recipe finished"
                        }
                    }, modifier = Modifier.weight(1f)) { Text("Play recipe") }
                }
                OutlinedButton(onClick = {
                    recipeJob?.cancel()
                    runStatus = "Recipe stopped"
                }, modifier = Modifier.fillMaxWidth()) { Text("Stop recipe") }
            }
            Text(runStatus, color = Color(0xFFFFC857), fontSize = 12.sp)
            Text("Firmware note: the SP621E's standard device-information service is queried separately for firmware/hardware revision. A missing 0x180A service means this firmware does not expose those fields through standard BLE; it does not mean firmware cannot be identified by other safe methods.", color = Color(0xFF9BA4B5), fontSize = 11.sp)
        }
    }
}
