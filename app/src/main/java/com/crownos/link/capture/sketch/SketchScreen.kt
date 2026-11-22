package com.crownos.link.capture.sketch

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.crownos.link.ui.kit.ButtonVariant
import com.crownos.link.ui.kit.CrownButton
import com.crownos.link.ui.kit.CrownIcons
import com.crownos.link.ui.theme.CrownTheme

private val INKS = listOf(Color(0xFF17151F), Color(0xFFE5484D), Color(0xFF3E63DD), Color(0xFF30A46C), Color(0xFFF76B15))
private val NIBS = listOf(2.dp, 4.dp, 8.dp)

/** Hands back the finished sketch and the size of the area it was drawn in. */
@Composable
fun SketchScreen(onDone: (Sketch, IntSize) -> Unit, onCancel: () -> Unit) {
    var sketch by remember { mutableStateOf(Sketch()) }
    var drawing by remember { mutableStateOf<InkStroke?>(null) }
    var area by remember { mutableStateOf(IntSize.Zero) }
    var ink by remember { mutableIntStateOf(0) }
    var nib by remember { mutableIntStateOf(1) }
    var stylusSeen by remember { mutableStateOf(false) }
    val nibWidth = with(LocalDensity.current) { NIBS[nib].toPx() }
    val argb = INKS[ink].toArgb()

    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            CrownButton("Cancel", onCancel, variant = ButtonVariant.Ghost)
            Box(Modifier.weight(1f))
            CrownButton(null, { sketch = sketch.undo() }, icon = CrownIcons.Undo2, enabled = sketch.canUndo)
            CrownButton(null, { sketch = sketch.redo() }, icon = CrownIcons.Redo2, enabled = sketch.canRedo)
            CrownButton("Done", { onDone(sketch, area) }, variant = ButtonVariant.Primary, enabled = sketch.canUndo && area != IntSize.Zero)
        }
        Canvas(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(Color.White)
                .onSizeChanged { area = it }
                .pointerInput(argb, nibWidth) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        if (down.type == PointerType.Stylus) stylusSeen = true
                        if (stylusSeen && down.type != PointerType.Stylus) return@awaitEachGesture
                        val points = mutableListOf(down.inkPoint())
                        drawing = InkStroke(points.toList(), argb, nibWidth)
                        down.consume()
                        drag(down.id) { change ->
                            change.historical.forEach { points += InkPoint(it.position.x, it.position.y, change.inkPressure()) }
                            points += change.inkPoint()
                            drawing = InkStroke(points.toList(), argb, nibWidth)
                            change.consume()
                        }
                        sketch = sketch.add(InkStroke(points, argb, nibWidth))
                        drawing = null
                    }
                },
        ) {
            drawIntoCanvas { canvas -> SketchRenderer.draw(canvas.nativeCanvas, sketch.strokes + listOfNotNull(drawing), 1f) }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            INKS.forEachIndexed { index, color -> Swatch(color, SWATCH_SIZE, index == ink) { ink = index } }
            Box(Modifier.weight(1f))
            NIBS.forEachIndexed { index, width -> Swatch(INKS[ink], width + NIB_PADDING, index == nib) { nib = index } }
        }
    }
}

private val SWATCH_SIZE = 28.dp
private val NIB_PADDING = 10.dp

@Composable
private fun Swatch(color: Color, size: Dp, selected: Boolean, onClick: () -> Unit) {
    val ring = if (selected) CrownTheme.accent.end else Color.Transparent
    Box(Modifier.size(SWATCH_SIZE + 8.dp).border(2.dp, ring, CircleShape).clip(CircleShape).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Box(Modifier.size(size.coerceAtMost(SWATCH_SIZE)).background(color, CircleShape))
    }
}

private fun PointerInputChange.inkPressure(): Float = if (type == PointerType.Stylus) pressure else 1f

private fun PointerInputChange.inkPoint() = InkPoint(position.x, position.y, inkPressure())
