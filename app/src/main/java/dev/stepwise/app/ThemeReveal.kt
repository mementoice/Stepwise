package dev.stepwise.app

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import kotlin.math.hypot
import kotlin.math.max
import kotlinx.coroutines.launch

/** Call with the circle's centre and the theme change to apply. */
val LocalThemeSwitch = staticCompositionLocalOf<(Offset, () -> Unit) -> Unit> { { _, change -> change() } }

/** Freezes a picture of the old theme on top, then cuts a growing circle out of it. */
@Composable
fun ThemeReveal(content: @Composable () -> Unit) {
    val layer = rememberGraphicsLayer()
    val scope = rememberCoroutineScope()
    val progress = remember { Animatable(0f) }
    var old by remember { mutableStateOf<ImageBitmap?>(null) }
    var origin by remember { mutableStateOf(Offset.Zero) }
    var running by remember { mutableStateOf(false) }
    val switch: (Offset, () -> Unit) -> Unit = remember {
        { center, change ->
            if (!running) {
                running = true
                scope.launch {
                    try {
                        val shot = layer.toImageBitmap()
                        progress.snapTo(0f)
                        origin = center
                        old = shot
                        change()
                        // Let the new theme finish its first, heaviest frame while still covered.
                        repeat(2) { withFrameNanos {} }
                        progress.animateTo(1f, tween(750, easing = FastOutSlowInEasing))
                    } finally {
                        old = null
                        running = false
                    }
                }
            }
        }
    }
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().drawWithContent {
            layer.record { this@drawWithContent.drawContent() }
            drawLayer(layer)
        }) {
            CompositionLocalProvider(LocalThemeSwitch provides switch, content = content)
        }
        old?.let { picture ->
            Canvas(Modifier.fillMaxSize().pointerInput(Unit) {
                awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } }
            }) {
                val reach = hypot(max(origin.x, size.width - origin.x), max(origin.y, size.height - origin.y))
                val hole = Path().apply { addOval(Rect(origin, reach * progress.value)) }
                clipPath(hole, ClipOp.Difference) { drawImage(picture) }
            }
        }
    }
}
