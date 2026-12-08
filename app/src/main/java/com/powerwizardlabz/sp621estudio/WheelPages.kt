package com.powerwizardlabz.sp621estudio

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

private data class EffectPreset(val id: Int, val name: String)
private val sp621Effects = listOf(
    EffectPreset(1, "Rainbow"),
    EffectPreset(2, "Rainbow Metor"),
    EffectPreset(3, "Rainbow Stars"),
    EffectPreset(4, "Rainbow Spin"),
    EffectPreset(5, "Red/Yellow Fire"),
    EffectPreset(6, "Red/Purple Fire"),
    EffectPreset(7, "Green/Yellow Fire"),
    EffectPreset(8, "Green/Cyan Fire"),
    EffectPreset(9, "Blue/Purple Fire"),
    EffectPreset(10, "Blue/Cyan Fire"),
    EffectPreset(11, "Red Comet"),
    EffectPreset(12, "Green Comet"),
    EffectPreset(13, "Blue Comet"),
    EffectPreset(14, "Yellow Comet"),
    EffectPreset(15, "Cyan Comet"),
    EffectPreset(16, "Purple Comet"),
    EffectPreset(17, "White Comet"),
    EffectPreset(18, "Red Meteor"),
    EffectPreset(19, "Green Meteor"),
    EffectPreset(20, "Blue Meteor"),
    EffectPreset(21, "Yellow Meteor"),
    EffectPreset(22, "Cyan Meteor"),
    EffectPreset(23, "Purple Meteor"),
    EffectPreset(24, "White Meteor"),
    EffectPreset(25, "Red/Green Gradual Snake"),
    EffectPreset(26, "Red/Blue Gradual Snake"),
    EffectPreset(27, "Red/Yellow Gradual Snake"),
    EffectPreset(28, "Red/Cyan Gradual Snake"),
    EffectPreset(29, "Red/Purple Gradual Snake"),
    EffectPreset(30, "Red/White Gradual Snake"),
    EffectPreset(31, "Green/Blue Gradual Snake"),
    EffectPreset(32, "Green/Yellow Gradual Snake"),
    EffectPreset(33, "Green/Cyan Gradual Snake"),
    EffectPreset(34, "Green/Purple Gradual Snake"),
    EffectPreset(35, "Green/White Gradual Snake"),
    EffectPreset(36, "Blue/Yellow Gradual Snake"),
    EffectPreset(37, "Blue/Cyan Gradual Snake"),
    EffectPreset(38, "Blue/Purple Gradual Snake"),
    EffectPreset(39, "Blue/White Gradual Snake"),
    EffectPreset(40, "Yellow/Cyan Gradual Snake"),
    EffectPreset(41, "Yellow/Purple Gradual Snake"),
    EffectPreset(42, "Yellow/White Gradual Snake"),
    EffectPreset(43, "Cyan/Purple Gradual Snake"),
    EffectPreset(44, "Cyan/White Gradual Snake"),
    EffectPreset(45, "Purple/White Gradual Snake"),
    EffectPreset(46, "Red Wave"),
    EffectPreset(47, "Green Wave"),
    EffectPreset(48, "Blue Wave"),
    EffectPreset(49, "Yellow Wave"),
    EffectPreset(50, "Cyan Wave"),
    EffectPreset(51, "Purple Wave"),
    EffectPreset(52, "White Wave"),
    EffectPreset(53, "Red/Green Wave"),
    EffectPreset(54, "Red/Blue Wave"),
    EffectPreset(55, "Red/Yellow Wave"),
    EffectPreset(56, "Red/Cyan Wave"),
    EffectPreset(57, "Red/Purple Wave"),
    EffectPreset(58, "Red/White Wave"),
    EffectPreset(59, "Green/Blue Wave"),
    EffectPreset(60, "Green/Yellow Wave"),
    EffectPreset(61, "Green/Cyan Wave"),
    EffectPreset(62, "Green/Purple Wave"),
    EffectPreset(63, "Green/White Wave"),
    EffectPreset(64, "Blue/Yellow Wave"),
    EffectPreset(65, "Blue/Cyan Wave"),
    EffectPreset(66, "Blue/Purple Wave"),
    EffectPreset(67, "Blue/White Wave"),
    EffectPreset(68, "Yellow/Cyan Wave"),
    EffectPreset(69, "Yellow/Purple Wave"),
    EffectPreset(70, "Yellow/White Wave"),
    EffectPreset(71, "Cyan/Purple Wave"),
    EffectPreset(72, "Cyan/White Wave"),
    EffectPreset(73, "Purple/White Wave"),
    EffectPreset(74, "Red Stars"),
    EffectPreset(75, "Green Stars"),
    EffectPreset(76, "Blue Stars"),
    EffectPreset(77, "Yellow Stars"),
    EffectPreset(78, "Cyan Stars"),
    EffectPreset(79, "Purple Stars"),
    EffectPreset(80, "White Stars"),
    EffectPreset(81, "Red Background Stars"),
    EffectPreset(82, "Green Background Stars"),
    EffectPreset(83, "Blue Background Stars"),
    EffectPreset(84, "Yellow Background Stars"),
    EffectPreset(85, "Cyan Background Stars"),
    EffectPreset(86, "Purple Background Stars"),
    EffectPreset(87, "Red/White Background Stars"),
    EffectPreset(88, "Green/White Background Stars"),
    EffectPreset(89, "Blue/White Background Stars"),
    EffectPreset(90, "Yellow/White Background Stars"),
    EffectPreset(91, "Cyan/White Background Stars"),
    EffectPreset(92, "Purple/White Background Stars"),
    EffectPreset(93, "White/White Background Stars"),
    EffectPreset(94, "Red Breath"),
    EffectPreset(95, "Green Breath"),
    EffectPreset(96, "Blue Breath"),
    EffectPreset(97, "Yellow Breath"),
    EffectPreset(98, "Cyan Breath"),
    EffectPreset(99, "Purple Breath"),
    EffectPreset(100, "White Breath"),
    EffectPreset(101, "Red Stacking"),
    EffectPreset(102, "Green Stacking"),
    EffectPreset(103, "Blue Stacking"),
    EffectPreset(104, "Yellow Stacking"),
    EffectPreset(105, "Cyan Stacking"),
    EffectPreset(106, "Purple Stacking"),
    EffectPreset(107, "White Stacking"),
    EffectPreset(108, "Full Color Stack"),
    EffectPreset(109, "Red to Green Stack"),
    EffectPreset(110, "Green to Blue Stack"),
    EffectPreset(111, "Blue to Yellow Stack"),
    EffectPreset(112, "Yellow to Cyan Stack"),
    EffectPreset(113, "Cyan to Purple Stack"),
    EffectPreset(114, "Purple to White Stack"),
    EffectPreset(115, "Red/Blue/White Snake"),
    EffectPreset(116, "Green/Yellow/White Snake"),
    EffectPreset(117, "Red/Green/White Snake"),
    EffectPreset(118, "Red/Yellow Snake"),
    EffectPreset(119, "Red/White Snake"),
    EffectPreset(120, "Green/White Snake"),
    EffectPreset(121, "Red Comet Spin"),
    EffectPreset(122, "Green Comet Spin"),
    EffectPreset(123, "Blue Comet Spin"),
    EffectPreset(124, "Yellow Comet Spin"),
    EffectPreset(125, "Cyan Comet Spin"),
    EffectPreset(126, "Purple Comet Spin"),
    EffectPreset(127, "White Comet Spin"),
    EffectPreset(128, "Red Dot Spin"),
    EffectPreset(129, "Green Dot Spin"),
    EffectPreset(130, "Blue Dot Spin"),
    EffectPreset(131, "Yellow Dot Spin"),
    EffectPreset(132, "Cyan Dot Spin"),
    EffectPreset(133, "Purple Dot Spin"),
    EffectPreset(134, "White Dot Spin"),
    EffectPreset(135, "Red Segment Spin"),
    EffectPreset(136, "Green Segment Spin"),
    EffectPreset(137, "Blue Segment Spin"),
    EffectPreset(138, "Yellow Segment Spin"),
    EffectPreset(139, "Cyan Segment Spin"),
    EffectPreset(140, "Purple Segment Spin"),
    EffectPreset(141, "White Segment Spin"),
    EffectPreset(142, "Gradient"),
    EffectPreset(190, "Solid Color")
)

@Composable
fun WheelStudio(
    controller: SpBleController,
    red: Float, green: Float, blue: Float, brightness: Float,
    onColorChanged: (Float, Float, Float) -> Unit,
    speed: Float, onSpeedChanged: (Float) -> Unit,
    length: Float, onLengthChanged: (Float) -> Unit,
    controllerEffectId: Int,
    controllerMode: Int
) {
    var page by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    val colors = remember { (0 until 36).map { Color.hsv(it * 10f, 1f, 1f) } }
    val colorState = rememberLazyListState()
    val effectState = rememberLazyListState()
    val effects = remember(controllerEffectId) {
        val entries = sp621Effects.toMutableList()
        if (entries.none { it.id == controllerEffectId }) {
            val observedName = BanlanXProtocol.musicEffects.firstOrNull { it.first == controllerEffectId }?.second
                ?: when (controllerEffectId) {
                    0xBF -> "White effect (observed)"
                    0xBE -> "Solid colour (observed)"
                    else -> "Uncatalogued effect 0x" + controllerEffectId.toString(16).uppercase()
                }
            entries.add(EffectPreset(controllerEffectId, observedName))
        }
        entries.sortedBy { it.id }
    }
    val selectedColor by remember { derivedStateOf {
        val center = (colorState.layoutInfo.viewportStartOffset + colorState.layoutInfo.viewportEndOffset) / 2
        colorState.layoutInfo.visibleItemsInfo.minByOrNull { abs(it.offset + it.size / 2 - center) }?.index ?: 0
    } }
    val selectedEffect by remember { derivedStateOf {
        val center = (effectState.layoutInfo.viewportStartOffset + effectState.layoutInfo.viewportEndOffset) / 2
        effectState.layoutInfo.visibleItemsInfo.minByOrNull { abs(it.offset + it.size / 2 - center) }?.index ?: 0
    } }
    var suppressColorCommand by remember { mutableStateOf(true) }
    var suppressEffectCommand by remember { mutableStateOf(true) }
    val currentColor = Color(
        red.coerceIn(0f, 255f) / 255f,
        green.coerceIn(0f, 255f) / 255f,
        blue.coerceIn(0f, 255f) / 255f
    )

    // Incoming controller notifications reposition the wheel without echoing commands.
    LaunchedEffect(red, green, blue) {
        suppressColorCommand = true
        val hsv = FloatArray(3)
        android.graphics.Color.RGBToHSV(red.toInt().coerceIn(0, 255), green.toInt().coerceIn(0, 255), blue.toInt().coerceIn(0, 255), hsv)
        val index = ((hsv[0] / 10f).toInt()).coerceIn(0, 35)
        colorState.animateScrollToItem(index)
        delay(220)
        suppressColorCommand = false
    }
    LaunchedEffect(controllerEffectId, effects) {
        suppressEffectCommand = true
        val index = effects.indexOfFirst { it.id == controllerEffectId }.coerceAtLeast(0)
        effectState.animateScrollToItem(index)
        delay(220)
        suppressEffectCommand = false
    }
    LaunchedEffect(selectedColor, page) {
        if (page == 0 && !suppressColorCommand) {
            delay(140)
            val argb = colors[selectedColor].toArgb()
            val r = (argb shr 16 and 0xff).toFloat()
            val g = (argb shr 8 and 0xff).toFloat()
            val b = (argb and 0xff).toFloat()
            onColorChanged(r, g, b)
            controller.send(BanlanXProtocol.effect(0xBE))
            controller.send(BanlanXProtocol.rgb(r.toInt(), g.toInt(), b.toInt(), brightness.toInt()))
        }
    }
    LaunchedEffect(selectedEffect, page) {
        if (page == 1 && !suppressEffectCommand) {
            delay(140)
            effects.getOrNull(selectedEffect)?.let { controller.send(BanlanXProtocol.effect(it.id)) }
        }
    }

    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF171B27)), shape = RoundedCornerShape(24.dp)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text("LIGHTING WHEELS", color = Color(0xFFFFC857), fontSize = 11.sp, letterSpacing = 1.8.sp)
            Text("Live controller state • " + when (controllerMode) {
                0 -> "Single effect"
                1 -> "Auto dynamic"
                2 -> "Auto music"
                else -> "Mode $controllerMode"
            }, color = Color(0xFF9BA4B5), fontSize = 12.sp)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { page = 0 }, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(
                    containerColor = if (page == 0) Color(0xFFFFC857) else Color(0xFF293143),
                    contentColor = if (page == 0) Color(0xFF11141C) else Color.White
                )) { Text("Colour wheel") }
                Button(onClick = { page = 1 }, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(
                    containerColor = if (page == 1) Color(0xFFFFC857) else Color(0xFF293143),
                    contentColor = if (page == 1) Color(0xFF11141C) else Color.White
                )) { Text("Effect wheel") }
            }
            if (page == 0) {
                Text("Swipe the wheel to choose a colour", color = Color(0xFF9BA4B5), fontSize = 13.sp)
                Box(Modifier.fillMaxWidth().height(164.dp), contentAlignment = Alignment.Center) {
                    LazyRow(state = colorState, flingBehavior = rememberSnapFlingBehavior(lazyListState = colorState),
                        contentPadding = PaddingValues(horizontal = 112.dp), horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        itemsIndexed(colors) { index, color ->
                            val selected = index == selectedColor
                            Surface(onClick = { scope.launch { colorState.animateScrollToItem(index) } },
                                modifier = Modifier.size(if (selected) 78.dp else 58.dp),
                                shape = CircleShape, color = color,
                                border = androidx.compose.foundation.BorderStroke(if (selected) 4.dp else 1.dp,
                                    Color.White.copy(alpha = if (selected) 1f else 0.3f)),
                                shadowElevation = if (selected) 12.dp else 2.dp) {}
                        }
                    }
                }
                Text("Controller colour  •  R ${red.toInt()}  G ${green.toInt()}  B ${blue.toInt()}",
                    color = Color(0xFF9BA4B5), fontSize = 12.sp)
                Box(Modifier.fillMaxWidth().height(52.dp).background(currentColor, RoundedCornerShape(16.dp)))
                Text("Wheel selection sends the solid-colour command and RGB values. External changes in BanlanX move this wheel too.",
                    color = Color(0xFF9BA4B5), fontSize = 12.sp)
            } else {
                val activeEffect = effects.getOrNull(selectedEffect)
                Text("Swipe to browse the effect catalogue • unknown IDs are kept visible",
                    color = Color(0xFF9BA4B5), fontSize = 13.sp)
                Box(Modifier.fillMaxWidth().height(184.dp), contentAlignment = Alignment.Center) {
                    LazyRow(state = effectState, flingBehavior = rememberSnapFlingBehavior(lazyListState = effectState),
                        contentPadding = PaddingValues(horizontal = 104.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        itemsIndexed(effects) { index, effect ->
                            val selected = index == selectedEffect
                            Surface(onClick = { scope.launch { effectState.animateScrollToItem(index) } },
                                modifier = Modifier.size(if (selected) 142.dp else 112.dp), shape = CircleShape,
                                color = if (selected) Color(0xFF3A3440) else Color(0xFF222A39),
                                border = androidx.compose.foundation.BorderStroke(if (selected) 3.dp else 1.dp,
                                    if (selected) Color(0xFFFFC857) else Color(0xFF465064)),
                                shadowElevation = if (selected) 12.dp else 2.dp) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(10.dp)) {
                                    Text(effect.name, color = Color.White, fontSize = if (selected) 13.sp else 10.sp,
                                        textAlign = TextAlign.Center, lineHeight = 15.sp)
                                }
                            }
                        }
                    }
                }
                Text(activeEffect?.name ?: "Unknown effect", style = MaterialTheme.typography.titleLarge,
                    color = Color(0xFFFFC857), textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                Text("Controller effect ID: 0x" + (activeEffect?.id ?: controllerEffectId).toString(16).uppercase().padStart(2, '0'),
                    color = Color(0xFF9BA4B5), fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                ValueSlider("Effect speed", speed, 1f, 10f, onSpeedChanged)
                Button(onClick = { controller.send(BanlanXProtocol.speed(speed.toInt())) }, modifier = Modifier.fillMaxWidth()) { Text("Set speed") }
                ValueSlider("Effect length", length, 1f, 150f, onLengthChanged)
                Button(onClick = { controller.send(BanlanXProtocol.length(length.toInt())) }, modifier = Modifier.fillMaxWidth()) { Text("Set length") }
            }
        }
    }
}
