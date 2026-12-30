package dev.stepwise.app

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

val LocalReturning = staticCompositionLocalOf { false }

@Composable
fun Modifier.swipeBack(enabled: Boolean, onBack: () -> Unit): Modifier {
    val progress = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    PredictiveBackHandler(enabled) { events ->
        try {
            events.collect { event -> progress.snapTo(event.progress.coerceIn(0f, 1f)) }
            // Keep the outgoing layer at the gesture position while pageMotion finishes the slide and fade.
            onBack()
        } catch (cancelled: CancellationException) {
            scope.launch { progress.animateTo(0f, spring(.78f, 520f)) }
            throw cancelled
        }
    }
    return graphicsLayer {
        translationX = size.width * .25f * progress.value
        alpha = 1f - .6f * progress.value
    }
}

@Composable
fun Modifier.tileEntrance(tool: Tool, home: Boolean): Modifier {
    if (LocalReturning.current) return this
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        progress.animateTo(1f, keyframes {
            durationMillis = 365
            delayMillis = tool.ordinal * 34
            0f at 0 using LinearOutSlowInEasing
            1.08f at 235 using FastOutSlowInEasing
        })
    }
    return graphicsLayer {
        val remaining = 1f - progress.value
        transformOrigin = androidx.compose.ui.graphics.TransformOrigin(.5f, .2f)
        translationY = remaining * 32.dp.toPx()
        rotationZ = if (!home) 0f else remaining * when (tool) {
            Tool.Tasks -> -2f
            Tool.Compiler -> -5f
            Tool.Estimator -> 5f
            Tool.Judge -> 2f
        }
        scaleX = 1f - remaining * .09f
        scaleY = 1f - remaining * .15f
        alpha = (.3f + progress.value * .7f).coerceIn(0f, 1f)
    }
}

data class Route(val page: Page, val tool: Tool, val depth: Int)

fun AnimatedContentTransitionScope<Route>.pageMotion(): ContentTransform {
    val delta = targetState.depth - initialState.depth
    if (delta < 0) {
        // Fade through: the old screen clears first, so the two never read on top of each other.
        val reveal = slideInHorizontally(tween(400, easing = LinearOutSlowInEasing)) { -it / 6 } +
            fadeIn(tween(300, delayMillis = 90, easing = LinearOutSlowInEasing))
        val dismiss = slideOutHorizontally(tween(300, easing = FastOutSlowInEasing)) { it / 3 } +
            fadeOut(tween(200, easing = FastOutLinearInEasing))
        return (reveal togetherWith dismiss).apply {
            targetContentZIndex = targetState.depth.toFloat()
        }.using(null)
    }
    val forward = delta > 0 || (delta == 0 && targetState.page.ordinal > initialState.page.ordinal)
    val direction = if (forward) 1 else -1
    val tabs = targetState.depth == 0 && initialState.depth == 0
    val arrive = slideInHorizontally(tween(310, easing = LinearOutSlowInEasing)) {
        direction * it / if (tabs) 5 else 3
    } + fadeIn(tween(180, delayMillis = 45)) +
        scaleIn(tween(300, easing = LinearOutSlowInEasing), initialScale = if (tabs) .99f else .94f)
    val leave = slideOutHorizontally(tween(155)) { -direction * it / 7 } +
        fadeOut(tween(110)) + scaleOut(tween(155), targetScale = .96f)
    return (arrive togetherWith leave).apply {
        targetContentZIndex = targetState.depth.toFloat()
    }.using(null)
}

@Composable
fun Modifier.springPress(source: MutableInteractionSource, down: Float = .91f): Modifier {
    val pressed by source.collectIsPressedAsState()
    val scale = animateFloatAsState(
        if (pressed) down else 1f,
        spring(dampingRatio = if (pressed) 1f else .52f, stiffness = if (pressed) 1500f else 530f),
        label = "Press and release"
    )
    return graphicsLayer { scaleX = scale.value; scaleY = scale.value }
}

@Composable
fun Modifier.completionBounce(done: Boolean): Modifier {
    val size = remember { Animatable(1f) }
    var previous by remember { mutableStateOf(done) }
    LaunchedEffect(done) {
        if (previous != done) {
            previous = done
            size.animateTo(if (done) 1.32f else .82f, tween(95))
            size.animateTo(1f, spring(.46f, 510f))
        }
    }
    return graphicsLayer {
        scaleX = size.value
        scaleY = size.value
        rotationZ = (1f - size.value) * 28f
    }
}
