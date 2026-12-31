package dev.stepwise.app

import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.*
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.*
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import android.view.HapticFeedbackConstants
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.res.painterResource
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*

class MainActivity : ComponentActivity() {
    private val model by viewModels<AppModel>()
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // A fresh start means any downloaded update has been installed or dropped.
        if (savedInstanceState == null) AppUpdater.cleanUp(this)
        setContent {
            val vm = model
            val dark = when (vm.theme) {
                Theme.System -> isSystemInDarkTheme()
                Theme.Light -> false
                else -> true
            }
            val colors = if (vm.dynamic && Build.VERSION.SDK_INT >= 31) {
                if (dark) dynamicDarkColorScheme(LocalContext.current) else dynamicLightColorScheme(LocalContext.current)
            } else if (dark) darkColorScheme(primary = Color(0xffb8e899), secondaryContainer = Color(0xff32563f),
                onSecondaryContainer = Color.White, background = Color(0xff141915), surface = Color(0xff141915))
            else lightColorScheme(primary = Color(0xff285741), secondaryContainer = Color(0xffcaf29e),
                onSecondaryContainer = Color(0xff173323), background = Color(0xfff9faf5), surface = Color(0xfff9faf5))
            MaterialTheme(typography = StepwiseType, colorScheme = if (vm.theme == Theme.Black) colors.copy(background = Color.Black, surface = Color.Black) else colors) {
                // Status and navigation bar icons follow the app's theme, not the phone's.
                LaunchedEffect(dark) {
                    val bars = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT) { dark }
                    enableEdgeToEdge(bars, bars)
                }
                val view = LocalView.current
                CompositionLocalProvider(LocalPulse provides { kind ->
                    if (vm.haptics) view.performHapticFeedback(kind)
                    Unit
                }) {
                    if (vm.ready) ThemeReveal { Shell(vm) }
                    WhatsNewAfterUpdate()
                    UpdatePopup()
                }
            }
        }
    }
}

val LocalPulse = staticCompositionLocalOf<(Int) -> Unit> { {} }
const val Tick = HapticFeedbackConstants.VIRTUAL_KEY
const val LightTick = HapticFeedbackConstants.CLOCK_TICK
val Confirm = if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.VIRTUAL_KEY

@Composable
private fun Shell(vm: AppModel) {
    val pulse = LocalPulse.current
    val tabs = listOf(
        Triple(Page.Home, R.drawable.ph_house, R.drawable.ph_house_fill),
        Triple(Page.History, R.drawable.ph_clock_counter_clockwise, R.drawable.ph_clock_counter_clockwise_fill),
        Triple(Page.Settings, R.drawable.ph_gear_six, R.drawable.ph_gear_six_fill)
    )
    val nested = vm.page == Page.Editor || vm.page == Page.Archive
    val route = Route(vm.page, vm.tool, vm.depth)
    var barHeight by remember { mutableStateOf(0.dp) }
    Scaffold(modifier = Modifier.imePadding(), bottomBar = {
        AnimatedVisibility(!nested, enter = fadeIn(tween(320, delayMillis = 120)),
            exit = slideOutVertically(tween(160)) { it } + fadeOut(tween(125))) {
        Row(Modifier.navigationBarsPadding().fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)
            .selectableGroup(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            tabs.forEach { (page, icon, activeIcon) ->
                val selected = vm.page == page
                val source = remember { MutableInteractionSource() }
                val width by animateFloatAsState(if (selected) 1.35f else 1f, spring(.6f, 460f), label = "Active tab")
                val corner by animateDpAsState(if (selected) 36.dp else 20.dp, spring(.62f, 460f), label = "Tab corner")
                val lift = animateFloatAsState(if (selected) 1f else 0f, spring(.43f, 440f), label = "Tab icon")
                val colors = MaterialTheme.colorScheme
                val tint by animateColorAsState(if (selected) colors.primary.copy(alpha = .16f).compositeOver(colors.surface)
                    else colors.surfaceContainerHigh, tween(200), label = "Tab tint")
                Surface(shape = RoundedCornerShape(corner),
                    color = tint,
                    contentColor = if (selected) colors.primary else colors.onSurface,
                    modifier = Modifier.weight(width).springPress(source)) {
                    Column(Modifier.selectable(selected, interactionSource = source, indication = null, role = Role.Tab) {
                        if (!nested && !selected) { pulse(Tick); vm.go(page) }
                    }.padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(painterResource(if (selected) activeIcon else icon), null, Modifier.graphicsLayer {
                            translationY = -2.dp.toPx() * lift.value
                            scaleX = 1f + .15f * lift.value
                            scaleY = scaleX
                            if (page == Page.Settings) rotationZ = 60f * lift.value
                        })
                        Text(page.name, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Medium)
                    }
                }
            }
        }
        }
    }) { padding ->
        // Each screen keeps its own bottom inset, so nothing jumps when the bar leaves.
        if (!nested) barHeight = padding.calculateBottomPadding()
        val navigation = updateTransition(route, label = "Screen")
        navigation.AnimatedContent(modifier = Modifier.padding(top = padding.calculateTopPadding()).fillMaxSize(),
            transitionSpec = { pageMotion() }) { screen ->
        val isNested = screen.depth > 0
        val returning = remember(screen) { screen.depth < navigation.currentState.depth }
        val guard = if (screen == route) Modifier else Modifier.pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
            }
        }
        Box(guard.fillMaxSize().swipeBack(isNested && screen == route) { vm.back() }
            .background(MaterialTheme.colorScheme.background)
            .then(if (isNested) Modifier.navigationBarsPadding() else Modifier.padding(bottom = barHeight))) {
        Column(Modifier.fillMaxSize().wrapContentWidth().widthIn(max = 640.dp)
            .fillMaxWidth().padding(horizontal = 20.dp)) {
            Row(Modifier.fillMaxWidth().padding(vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                if (isNested) {
                    HeaderButton(R.drawable.ph_arrow_left_bold, "Back") { vm.back() }
                    Spacer(Modifier.width(14.dp))
                }
                Text(when (screen.page) {
                    Page.Home -> "Stepwise"
                    Page.Archive -> "${screen.tool.title} history"
                    Page.Editor -> screen.tool.title
                    else -> screen.page.name
                }, Modifier.weight(1f), style = StepwiseType.headlineLarge, fontWeight = FontWeight.SemiBold, fontSize = if (isNested) 23.sp else 40.sp,
                    lineHeight = if (isNested) 28.sp else 46.sp, letterSpacing = (-0.7).sp)
                if (!isNested) ThemeToggle(vm)
                if (screen.page == Page.Editor) HeaderButton(R.drawable.ph_clock_counter_clockwise, "History", !vm.busy) {
                    val selected = vm.tool
                    vm.go(Page.History)
                    vm.go(Page.Archive, selected)
                }
            }
            androidx.compose.animation.AnimatedVisibility(vm.busy) { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            androidx.compose.animation.AnimatedVisibility(vm.notice.isNotEmpty()) { Text(vm.notice, Modifier.padding(vertical = 10.dp)) }
            CompositionLocalProvider(LocalReturning provides returning) {
                when (screen.page) {
                    Page.Home -> Home(vm)
                    Page.History -> Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Tool.entries.forEach { tool -> Tile(tool, false, false) { vm.go(Page.Archive, tool) } }
                    }
                    Page.Archive -> Archive(vm, screen.tool)
                    Page.Editor -> Editor(vm, screen.tool, screen == route)
                    Page.Settings -> Settings(vm)
                }
            }
            }
            if (screen.page == Page.Archive) NewButton(Modifier.align(Alignment.BottomEnd).padding(16.dp)) {
                if (screen == route) { pulse(Tick); vm.go(Page.Editor) }
            }
        }
        }
    }
}

@Composable
private fun NewButton(modifier: Modifier, click: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    ExtendedFloatingActionButton(
        onClick = click,
        interactionSource = source,
        shape = RoundedCornerShape(24.dp),
        containerColor = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
        modifier = modifier.heightIn(min = 64.dp).springPress(source)
    ) {
        Icon(painterResource(R.drawable.ph_plus_bold), null)
        Text("New", Modifier.padding(start = 10.dp), style = StepwiseType.titleMedium, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun ThemeToggle(vm: AppModel) {
    val reveal = LocalThemeSwitch.current
    var center by remember { mutableStateOf(Offset.Zero) }
    val dark = when (vm.theme) {
        Theme.System -> isSystemInDarkTheme()
        Theme.Light -> false
        else -> true
    }
    AnimatedContent(dark, modifier = Modifier.onGloballyPositioned { center = it.boundsInRoot().center }, transitionSpec = {
        (fadeIn(tween(220)) + scaleIn(spring(.55f, 420f), initialScale = .6f)) togetherWith
            (fadeOut(tween(120)) + scaleOut(tween(120), targetScale = .6f))
    }, label = "Theme icon") { night ->
        HeaderButton(if (night) R.drawable.ph_sun_bold else R.drawable.ph_moon_bold,
            if (night) "Switch to light theme" else "Switch to dark theme") {
            reveal(center) { vm.appearance(if (dark) Theme.Light else Theme.Dark) }
        }
    }
}

@Composable
private fun HeaderButton(icon: Int, label: String, enabled: Boolean = true, click: () -> Unit) {
    val pulse = LocalPulse.current
    val source = remember { MutableInteractionSource() }
    FilledTonalIconButton(
        interactionSource = source,
        onClick = { pulse(Tick); click() }, enabled = enabled,
        modifier = Modifier.size(50.dp).springPress(source, .83f), shape = RoundedCornerShape(18.dp),
        colors = IconButtonDefaults.filledTonalIconButtonColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            contentColor = MaterialTheme.colorScheme.onSurface
        )
    ) { Icon(painterResource(icon), label) }
}

@Composable
private fun Home(vm: AppModel) {
    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Tile(Tool.Tasks, true, false) { vm.go(Page.Editor, Tool.Tasks) }
        FlowTiles(vm)
        Tile(Tool.Judge, true, false) { vm.go(Page.Editor, Tool.Judge) }
        Spacer(Modifier.height(6.dp))
    }
}

@Composable
private fun FlowTiles(vm: AppModel) {
    BoxWithConstraints {
        if (maxWidth < 320.dp) {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                for (tool in listOf(Tool.Compiler, Tool.Estimator)) Tile(tool, true, false) { vm.go(Page.Editor, tool) }
            }
        } else Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            for (tool in listOf(Tool.Compiler, Tool.Estimator)) {
                Box(Modifier.weight(1f)) { Tile(tool, true, true) { vm.go(Page.Editor, tool) } }
            }
        }
    }
}

@Composable
private fun Tile(tool: Tool, home: Boolean, half: Boolean, open: () -> Unit) {
    val ink = Color(0xff192e27)
    val pastel = listOf(0xffc8ef99, 0xffdcd5ff, 0xffffdfad, 0xffbae7ed)[tool.ordinal]
    val caption = listOf("Break a task into small steps", "Organize notes", "Plan your time", "Understand a message’s tone")[tool.ordinal]
    val hero = home && tool == Tool.Tasks
    val pulse = LocalPulse.current
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val tilt = animateFloatAsState(if (pressed) -14f else 0f, spring(.45f, 720f), label = "Tool tilt")
    val shape = when {
        hero -> RoundedCornerShape(42.dp, 42.dp, 42.dp, 12.dp)
        half -> RoundedCornerShape(24.dp)
        home -> RoundedCornerShape(12.dp, 36.dp, 36.dp, 36.dp)
        tool == Tool.Tasks -> RoundedCornerShape(30.dp, 30.dp, 6.dp, 6.dp)
        tool == Tool.Judge -> RoundedCornerShape(6.dp, 6.dp, 30.dp, 30.dp)
        else -> RoundedCornerShape(6.dp)
    }
    Surface(shape = shape, color = Color(pastel), contentColor = ink,
        modifier = Modifier.fillMaxWidth().then(if (half) Modifier.fillMaxHeight() else Modifier)
            .tileEntrance(tool, home).springPress(source, .95f)
            .clickable(interactionSource = source, indication = null, role = Role.Button) { pulse(Tick); open() }) {
        Column(Modifier.padding(if (home) 22.dp else 24.dp)) {
            if (home) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    val symbol = when (tool) {
                        Tool.Tasks -> R.drawable.ph_magic_wand_duotone
                        Tool.Compiler -> R.drawable.ph_list_checks_duotone
                        Tool.Estimator -> R.drawable.ph_timer_duotone
                        Tool.Judge -> R.drawable.ph_chat_circle_text_duotone
                    }
                    Icon(painterResource(symbol), null, Modifier.size(if (hero) 76.dp else 42.dp)
                        .graphicsLayer { rotationZ = tilt.value })
                    Box(Modifier.size(38.dp).background(ink, RoundedCornerShape(50)), contentAlignment = Alignment.Center) {
                        Icon(painterResource(R.drawable.ph_arrow_up_right_bold), null, Modifier.size(20.dp), tint = Color(pastel))
                    }
                }
                Spacer(Modifier.height(if (hero) 44.dp else 24.dp))
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(tool.title, Modifier.weight(1f), style = StepwiseType.titleLarge, fontWeight = FontWeight.SemiBold, fontSize = if (hero) 34.sp else 21.sp,
                    lineHeight = if (hero) 40.sp else 26.sp, letterSpacing = (-0.5).sp)
                if (!home) Icon(painterResource(R.drawable.ph_arrow_right_bold), null)
            }
            if (home) Text(caption, fontSize = 14.sp)
        }
    }
}
