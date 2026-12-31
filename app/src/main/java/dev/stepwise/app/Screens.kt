package dev.stepwise.app

import android.os.Build
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp

private fun flatten(steps: List<Step>, depth: Int = 0): List<Pair<Step, Int>> = buildList {
    for (step in steps) {
        add(step to depth)
        if (!step.collapsed) addAll(flatten(step.children, depth + 1))
    }
}

private class EditorFrame(var entry: Entry, var draft: String)

@Composable
fun Editor(vm: AppModel, tool: Tool, active: Boolean) {
    val pulse = LocalPulse.current
    // Retain the outgoing editor's content while the next tool slides in.
    val frame = remember { EditorFrame(vm.entry, vm.draft) }
    val entry = if (active) vm.entry else frame.entry
    val draft = if (active) vm.draft else frame.draft
    SideEffect { frame.entry = entry; frame.draft = draft }
    val tasks = tool == Tool.Tasks
    val steps = remember(entry.tree) { entry.steps() }
    val rows = remember(steps) { flatten(steps) }
    val ids = remember(rows) { rows.mapTo(linkedSetOf()) { it.first.id } }
    val previousIds = remember { java.util.concurrent.atomic.AtomicReference(ids) }
    val arrivals = remember(ids) {
        ids.asSequence().filterNot(previousIds.get()::contains)
            .take(8).withIndex().associate { it.value to it.index }
    }
    SideEffect { previousIds.set(ids) }
    val focus = LocalFocusManager.current
    val clipboard = LocalClipboardManager.current
    // Pasting adds to whatever is already typed.
    val paste: () -> Unit = {
        val copied = clipboard.getText()?.text?.trim().orEmpty()
        if (active && !vm.busy) {
            pulse(Tick)
            if (copied.isEmpty()) vm.notice = "Nothing to paste. Copy some text first."
            else {
                val text = if (tasks) copied.replace(Regex("\\s*\\n\\s*"), " ") else copied
                vm.draft = if (vm.draft.isBlank()) text else vm.draft.trimEnd() + (if (tasks) " " else "\n") + text
            }
        }
    }
    val addTask: () -> Unit = {
        if (!vm.busy && vm.draft.isNotBlank()) {
            pulse(Confirm)
            val step = Step(vm.draft.trim())
            vm.update(vm.entry.steps() + step)
            vm.draft = ""
            focus.clearFocus()
            // Without a key, or if the request fails, the task stays with its own Break down button.
            vm.generate(Tool.Tasks, step)
        }
    }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(if (tasks) 2.dp else 10.dp), contentPadding = PaddingValues(bottom = 30.dp)) {
        item {
            if (tasks) StepField(draft, { if (active) vm.draft = it }, tool.hint, enabled = !vm.busy,
                submit = addTask, trailing = {
                    val ready = draft.isNotBlank()
                    val turn = animateFloatAsState(if (ready) 0f else -90f, spring(.55f, 420f), label = "Add task")
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = paste, enabled = active && !vm.busy) {
                            Icon(painterResource(R.drawable.ph_clipboard_text_bold), "Paste from clipboard")
                        }
                        FilledIconButton(onClick = addTask, enabled = active && !vm.busy && ready,
                            modifier = Modifier.padding(end = 6.dp).size(48.dp).graphicsLayer { rotationZ = turn.value },
                            shape = RoundedCornerShape(17.dp)) {
                            Icon(painterResource(R.drawable.ph_plus_bold), "Add and break down")
                        }
                    }
                })
            else StepField(draft, { if (active) vm.draft = it }, tool.hint, enabled = !vm.busy, lines = 5)
        }
        if (!tasks) item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton(onClick = paste, enabled = !vm.busy, modifier = Modifier.heightIn(min = 56.dp),
                shape = RoundedCornerShape(18.dp)) {
                Icon(painterResource(R.drawable.ph_clipboard_text_bold), null, Modifier.size(20.dp))
                Text("Paste", Modifier.padding(start = 8.dp), style = StepwiseType.titleMedium)
            }
            Button(onClick = { pulse(Tick); vm.generate() }, enabled = !vm.busy && draft.isNotBlank(),
                modifier = Modifier.weight(1f).heightIn(min = 56.dp), shape = RoundedCornerShape(18.dp)) {
                Icon(painterResource(R.drawable.ph_sparkle_bold), null, Modifier.size(20.dp))
                Text(tool.action, Modifier.padding(start = 10.dp), style = StepwiseType.titleMedium)
            }
            }
        }
        if (!tasks && draft.isBlank()) item { Suggestions(tool) { if (active) vm.draft = it } }
        if (tasks) {
            item { BreakdownOptions(vm) }
            if (steps.isEmpty()) item { Suggestions(tool) { if (active) vm.draft = it } }
            items(rows, key = { it.first.id }) { (step, depth) ->
                val order = arrivals[step.id]
                val reveal = remember { Animatable(if (order == null) 1f else 0f) }
                LaunchedEffect(Unit) {
                    if (order != null) reveal.animateTo(1f, tween(260, order * 32, LinearOutSlowInEasing))
                }
                Column(Modifier.animateItem(fadeInSpec = tween(190), placementSpec = spring(.8f, 430f), fadeOutSpec = tween(130))
                    .graphicsLayer {
                        alpha = reveal.value
                        translationY = (1f - reveal.value) * -16.dp.toPx()
                        translationX = (1f - reveal.value) * -12.dp.toPx()
                    }) {
                    val next = rows.indexOfFirst { it.first.id == step.id } + 1
                    TaskRow(vm, step, steps, depth, next == rows.size || rows[next].second == 0)
                }
            }
        } else if (entry.input == draft.trim()) {
            if (steps.isNotEmpty()) {
                items(steps, key = { it.id }) { Text("•  ${it.text}", Modifier.animateItem()) }
                item { Button(onClick = { pulse(Confirm); vm.addList(steps) }, enabled = !vm.busy) { Text("Create Magic ToDo list") } }
            }
            if (entry.result.isNotEmpty()) item(key = entry.id) {
                Box(Modifier.animateItem()) { SelectionContainer { Text(entry.result) } }
            }
        }
    }
}

@Composable
private fun ThemePicker(vm: AppModel) {
    val pulse = LocalPulse.current
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for (mode in Theme.entries) {
            val selected = mode == vm.theme
            val paper = Color(0xfff7f8f2)
            val night = Color(0xff292e29)
            val palette = when (mode) {
                Theme.System -> listOf(paper, night)
                Theme.Light -> listOf(paper, paper)
                Theme.Dark -> listOf(night, night)
                Theme.Black -> listOf(Color.Black, Color.Black)
            }
            val tint by animateColorAsState(if (selected) colors.primary else colors.surfaceContainerHigh, tween(210), label = "Preview color")
            val zoom = animateFloatAsState(if (selected) 1f else .94f, spring(.48f, 480f), label = "Preview scale")
            Column(Modifier.weight(1f).graphicsLayer { scaleX = zoom.value; scaleY = zoom.value }.background(tint,
                 RoundedCornerShape(24.dp)).selectable(selected, interactionSource = null, indication = null, role = Role.RadioButton) {
                if (!selected) { pulse(Tick); vm.appearance(mode) }
            }.padding(5.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.fillMaxWidth().height(86.dp).background(Brush.linearGradient(
                    0.49f to palette.first(), 0.51f to palette.last()), RoundedCornerShape(20.dp)).padding(9.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Box(Modifier.fillMaxWidth(.5f).height(5.dp).background(Color(0xff77936a), RoundedCornerShape(50)))
                        Box(Modifier.fillMaxWidth().height(25.dp).background(Color(0xffc8ef99), RoundedCornerShape(8.dp)))
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            for (tint in listOf(0xffdcd5ff, 0xffffdfad)) Box(Modifier.weight(1f).height(19.dp)
                                .background(Color(tint), RoundedCornerShape(6.dp)))
                        }
                    }
                    if (selected) Icon(painterResource(R.drawable.ph_check_bold), null, Modifier.align(Alignment.BottomEnd)
                        .background(colors.primary, RoundedCornerShape(50)).padding(3.dp).size(18.dp), tint = colors.onPrimary)
                }
                Text(mode.name, Modifier.padding(vertical = 6.dp), style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Medium, color = if (selected) colors.onPrimary else colors.onSurface)
            }
        }
    }
}

@Composable
private fun Preference(title: String, summary: String, checked: Boolean? = null, onChange: () -> Unit) {
    val behavior = if (checked == null) Modifier.clickable(interactionSource = null, indication = null, role = Role.Button, onClick = onChange)
        else Modifier.toggleable(checked, interactionSource = null, indication = null, role = Role.Switch, onValueChange = { onChange() })
    Row(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerHigh, RoundedCornerShape(8.dp))
        .then(behavior).padding(horizontal = 20.dp, vertical = 15.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium)
            Text(summary, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (checked != null) Switch(checked, null) else Icon(painterResource(R.drawable.ph_caret_right_bold), null)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Settings(vm: AppModel) {
    var setup by remember { mutableStateOf(false) }
    val pulse = LocalPulse.current
    val colors = MaterialTheme.colorScheme
    Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Appearance", Modifier.padding(bottom = 8.dp), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Medium)
        ThemePicker(vm)
        Spacer(Modifier.height(10.dp))
        Column(Modifier.clipGroup(), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            if (Build.VERSION.SDK_INT >= 31) Preference("Wallpaper colors", "Use your Android palette", vm.dynamic) {
                pulse(Tick); vm.appearance(colors = !vm.dynamic)
            }
            Preference("Haptics", "Touch feedback for taps and tasks", vm.haptics) {
                vm.setFeedback(!vm.haptics)
                if (vm.haptics) pulse(Confirm)
            }
        }
        Text("AI settings", Modifier.padding(top = 20.dp, bottom = 8.dp), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Medium)
        Column(Modifier.clipGroup(), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            val status = if (vm.config.encrypted.isBlank()) "Set up provider and API key" else vm.config.model
            Preference(vm.config.provider.name, status) { pulse(Tick); setup = true }
            Column(Modifier.background(colors.surfaceContainerHigh, RoundedCornerShape(8.dp)).padding(20.dp)) { BreakdownOptions(vm) }
        }
        Text("AI actions send your input to your provider. History stays on this device.",
            Modifier.padding(12.dp), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        Text("Updates", Modifier.padding(top = 8.dp, bottom = 8.dp), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Medium)
        Column(Modifier.clipGroup(), verticalArrangement = Arrangement.spacedBy(3.dp)) { UpdatePreference() }
    }
    if (setup) ModalBottomSheet(onDismissRequest = { setup = false }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        AiSetup(vm) { setup = false }
    }
}

private fun Modifier.clipGroup() = this.clip(RoundedCornerShape(28.dp))

/** Check for updates: finds the newest released version on GitHub, downloads it and opens the installer. */
@Composable
private fun UpdatePreference() {
    val context = LocalContext.current
    val pulse = LocalPulse.current
    val state by AppUpdater.state.collectAsState()
    val installed = remember { AppUpdater.installed(context) }
    val ui = state.ui(installed)
    Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerHigh, RoundedCornerShape(8.dp))
        .padding(horizontal = 20.dp, vertical = 15.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                Text("Check for updates", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium)
                Text(ui.summary, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            FilledTonalButton(onClick = { pulse(Confirm); ui.onClick(context) }, enabled = ui.enabled) { Text(ui.button) }
        }
        val downloading = state as? UpdateState.Downloading
        if (downloading != null) LinearProgressIndicator(progress = { downloading.progress }, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun AiSetup(vm: AppModel, close: () -> Unit) {
    val pulse = LocalPulse.current
    var provider by remember(vm.config) { mutableStateOf(vm.config.provider) }
    var model by remember(vm.config) { mutableStateOf(vm.config.model) }
    var url by remember(vm.config) { mutableStateOf(vm.config.url) }
    var secret by remember { mutableStateOf("") }
    val next = Config(provider, url.trim(), model.trim())
    val saved = next == vm.config.copy(encrypted = "") && secret.isEmpty()
    Column(Modifier.imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("AI provider", Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Medium)
            TextButton(onClick = close) { Text("Close") }
        }
        for (pair in Provider.entries.chunked(2)) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            pair.forEach { item ->
                val active = provider == item
                Surface(onClick = {
                    pulse(Tick)
                    provider = item
                    model = item.model
                    url = item.url
                    secret = ""
                }, enabled = !vm.busy && !active, modifier = Modifier.weight(1f), shape = RoundedCornerShape(if (active) 28.dp else 14.dp),
                    color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (active) Icon(painterResource(R.drawable.ph_check_bold), null, Modifier.padding(end = 6.dp).size(18.dp))
                        Text(item.name)
                    }
                }
            }
        }
        if (provider == Provider.Custom) StepField(url, { url = it }, "HTTPS chat completions URL", enabled = !vm.busy, labeled = true)
        StepField(model, { model = it }, "Model ID", enabled = !vm.busy, labeled = true)
        val keySaved = vm.config.encrypted.isNotEmpty() && url == vm.config.url && provider == vm.config.provider
        StepField(secret, { secret = it }, if (keySaved) "API key saved · enter to replace" else "API key",
            enabled = !vm.busy, secret = true, labeled = true)
        Text("Changing providers or endpoints requires a new key.", style = MaterialTheme.typography.bodySmall)
        if (vm.notice.isNotEmpty()) Text(vm.notice)
        if (vm.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        Row {
            Button(onClick = { pulse(Confirm); vm.configure(next, secret); secret = "" },
                enabled = !vm.busy && next.url.startsWith("https://") && model.isNotBlank()) { Text("Save") }
            TextButton(onClick = { vm.generate(null) }, enabled = !vm.busy && saved && vm.config.encrypted.isNotEmpty()) { Text("Test connection") }
        }
        if (vm.config.encrypted.isNotEmpty()) TextButton(onClick = {
            vm.configure(vm.config, "", true)
            secret = ""
        }, enabled = !vm.busy) { Text("Remove saved key") }
        Spacer(Modifier.height(20.dp))
    }
}

