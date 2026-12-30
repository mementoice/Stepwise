package dev.stepwise.app

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp

private val Leaf = Color(0xffc8ef99)
private val Ink = Color(0xff192e27)

@Composable
fun BreakdownOptions(vm: AppModel) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Choice("Breakdown", Amount.entries, vm.amount) { vm.breakdown(count = it) }
        Choice("Wording", Wording.entries, vm.wording) { vm.breakdown(style = it) }
    }
}

@Composable
private fun <T : Enum<T>> Choice(title: String, options: List<T>, chosen: T, pick: (T) -> Unit) {
    val pulse = LocalPulse.current
    val colors = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, Modifier.padding(start = 4.dp), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Medium)
        Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            for (option in options) {
                val selected = option == chosen
                val fill by animateColorAsState(if (selected) colors.primary else colors.surfaceContainerHighest, label = "Choice")
                val corner by animateDpAsState(if (selected) 24.dp else 12.dp, spring(.65f, 500f), label = "Choice corner")
                Box(Modifier.weight(1f).heightIn(min = 48.dp).background(fill, RoundedCornerShape(corner))
                    .selectable(selected, interactionSource = null, indication = null, role = Role.RadioButton) {
                        if (!selected) { pulse(LightTick); pick(option) }
                    }, contentAlignment = Alignment.Center) {
                    Text(option.name, color = if (selected) colors.onPrimary else colors.onSurface,
                        style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

internal fun leaves(step: Step): List<Step> =
    if (step.children.isEmpty()) listOf(step) else step.children.flatMap(::leaves)

/** One row of a task card. Depth 0 is the card's header; [last] rounds off its bottom. */
@Composable
fun TaskRow(vm: AppModel, step: Step, steps: List<Step>, depth: Int, last: Boolean) {
    val pulse = LocalPulse.current
    val colors = MaterialTheme.colorScheme
    val root = depth == 0
    val top = if (root) 28.dp else 0.dp
    val bottom = if (last) 28.dp else 0.dp
    val content = if (root) Ink else colors.onSurface
    val working = vm.working == step.id
    val canSplit = step.children.isEmpty() && !step.done && depth < 30
    val indent = (depth - 1).coerceIn(0, 4)
    val guide = colors.outlineVariant
    val split = { pulse(Tick); vm.generate(Tool.Tasks, step) }

    Column(Modifier.fillMaxWidth().padding(top = if (root) 8.dp else 0.dp)
        .background(if (root) Leaf else colors.surfaceContainerHigh, RoundedCornerShape(top, top, bottom, bottom))
        // Tapping anywhere on the task folds it; the checkbox and buttons keep their own taps.
        .then(if (step.children.isEmpty()) Modifier else Modifier.clickable(interactionSource = null, indication = null,
            onClickLabel = if (step.collapsed) "Expand steps" else "Collapse steps") { pulse(Tick); vm.fold(step.id) })
        .padding(start = 8.dp, end = 4.dp, top = if (root) 10.dp else 2.dp, bottom = if (root || last) 10.dp else 2.dp)) {
        Row(Modifier.fillMaxWidth().drawBehind {
            for (level in 1..indent) {
                val x = (level * 22 - 10).dp.toPx()
                drawLine(guide, Offset(x, 0f), Offset(x, size.height), 2.dp.toPx(), StrokeCap.Round)
            }
        }.padding(start = (indent * 22).dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(48.dp).toggleable(step.done, enabled = !vm.busy, interactionSource = null, indication = null,
                role = Role.Checkbox) { value ->
                pulse(if (value) Confirm else Tick)
                vm.update(steps.change(step.id) { it.toggle(value) })
            }.semantics { contentDescription = step.text }, contentAlignment = Alignment.Center) {
                val fill by animateColorAsState(if (step.done) (if (root) Ink else colors.primary) else Color.Transparent, label = "Check")
                Box(Modifier.completionBounce(step.done).size(26.dp).background(fill, CircleShape)
                    .border(2.dp, if (step.done) fill else content.copy(alpha = .55f), CircleShape),
                    contentAlignment = Alignment.Center) {
                    if (step.done) Icon(painterResource(R.drawable.ph_check_bold), null, Modifier.size(16.dp),
                        tint = if (root) Leaf else colors.onPrimary)
                }
            }
            val ink by animateColorAsState(if (step.done) content.copy(alpha = .65f) else content, tween(180), label = "Task completion")
            Text(step.text, Modifier.weight(1f).padding(horizontal = 4.dp, vertical = 8.dp), color = ink,
                textDecoration = if (step.done) TextDecoration.LineThrough else TextDecoration.None,
                style = if (root) MaterialTheme.typography.titleLarge else MaterialTheme.typography.bodyLarge,
                fontWeight = if (root) FontWeight.Medium else FontWeight.Normal)
            if (!root && working) CircularProgressIndicator(Modifier.padding(14.dp).size(20.dp), strokeWidth = 2.5.dp)
            else if (!root && canSplit) IconButton(onClick = split, enabled = !vm.busy) {
                Icon(painterResource(R.drawable.ph_sparkle_bold), "Break down", Modifier.size(20.dp), tint = colors.primary)
            }
            if (step.children.isNotEmpty()) {
                val turn by animateFloatAsState(if (step.collapsed) 0f else 90f, spring(.6f, 500f), label = "Fold")
                IconButton(onClick = { pulse(Tick); vm.fold(step.id) }) {
                    Icon(painterResource(R.drawable.ph_caret_right_bold), if (step.collapsed) "Expand steps" else "Collapse steps",
                        Modifier.size(20.dp).graphicsLayer { rotationZ = turn }, tint = content)
                }
            }
            TaskMenu(vm, step, steps, depth, content)
        }
        if (root && step.children.isNotEmpty()) {
            val all = leaves(step)
            val done = all.count(Step::done)
            val progress by animateFloatAsState(done.toFloat() / all.size, spring(.75f, 260f), label = "Progress")
            Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 16.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f).height(10.dp).background(Ink.copy(alpha = .14f), CircleShape)) {
                    Box(Modifier.fillMaxWidth(progress.coerceIn(0f, 1f)).fillMaxHeight().background(Ink, CircleShape))
                }
                Text("$done of ${all.size}", Modifier.padding(start = 12.dp), color = Ink,
                    style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Medium)
            }
        }
        if (root && (canSplit || working)) Button(onClick = split, enabled = !vm.busy,
            modifier = Modifier.fillMaxWidth().padding(start = 8.dp, end = 12.dp, top = 6.dp).heightIn(min = 52.dp),
            shape = RoundedCornerShape(18.dp), colors = ButtonDefaults.buttonColors(
                containerColor = Ink, contentColor = Leaf, disabledContainerColor = Ink.copy(alpha = .7f), disabledContentColor = Leaf)) {
            if (working) CircularProgressIndicator(Modifier.size(20.dp), color = Leaf, strokeWidth = 2.5.dp)
            else Icon(painterResource(R.drawable.ph_sparkle_bold), null, Modifier.size(20.dp))
            Text(if (working) "Breaking it down…" else "Break down", Modifier.padding(start = 10.dp), style = StepwiseType.titleMedium)
        }
    }
}

@Composable
private fun TaskMenu(vm: AppModel, step: Step, steps: List<Step>, depth: Int, tint: Color) {
    val pulse = LocalPulse.current
    var menu by remember { mutableStateOf(false) }
    var action by remember { mutableStateOf("") }
    var text by remember { mutableStateOf("") }
    Box {
        IconButton(onClick = { pulse(Tick); menu = true }, enabled = !vm.busy) {
            Icon(painterResource(R.drawable.ph_dots_three_vertical_bold), "Task options", tint = tint.copy(alpha = .7f))
        }
        DropdownMenu(menu, { menu = false }, shape = RoundedCornerShape(20.dp)) {
            for (choice in listOf("Edit", "Add subtask", "Estimate time", "Delete")) {
                DropdownMenuItem(text = { Text(choice) }, enabled = choice != "Add subtask" || depth < 30, onClick = {
                    menu = false
                    if (choice == "Estimate time") vm.generate(Tool.Estimator, step)
                    else {
                        text = if (choice == "Edit") step.text else ""
                        action = choice
                    }
                })
            }
        }
    }
    if (action.isNotEmpty()) AlertDialog(onDismissRequest = { action = "" }, title = { Text(action) },
        text = {
            if (action == "Delete") Text("Delete this task and all its subtasks?")
            else StepField(text, { text = it }, "Task name", lines = 2)
        },
        confirmButton = {
            TextButton(enabled = action == "Delete" || text.isNotBlank(), onClick = {
                pulse(Confirm)
                vm.update(steps.change(step.id) {
                    when (action) {
                        "Edit" -> it.copy(text = text.trim())
                        "Delete" -> null
                        else -> it.copy(children = it.children + Step(text.trim()), done = false, collapsed = false)
                    }
                })
                action = ""
            }) { Text(if (action == "Delete") "Delete" else "Save") }
        }, dismissButton = { TextButton(onClick = { action = "" }) { Text("Cancel") } })
}
