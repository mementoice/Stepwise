package dev.stepwise.app

import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private val Ink = Color(0xff192e27)

internal val Tool.tint get() = when (this) {
    Tool.Tasks -> Color(0xffc8ef99)
    Tool.Compiler -> Color(0xffdcd5ff)
    Tool.Estimator -> Color(0xffffdfad)
    Tool.Judge -> Color(0xffbae7ed)
}

internal val Tool.symbol get() = when (this) {
    Tool.Tasks -> R.drawable.ph_magic_wand_duotone
    Tool.Compiler -> R.drawable.ph_list_checks_duotone
    Tool.Estimator -> R.drawable.ph_timer_duotone
    Tool.Judge -> R.drawable.ph_chat_circle_text_duotone
}

private fun day(millis: Long): LocalDate = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDate()

private fun heading(date: LocalDate, today: LocalDate) = when (date) {
    today -> "Today"
    today.minusDays(1) -> "Yesterday"
    else -> date.format(DateTimeFormatter.ofPattern(if (date.year == today.year) "EEEE, d MMMM" else "d MMMM yyyy"))
}

private fun time(millis: Long) = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault())
    .format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT))

@Composable
fun Archive(vm: AppModel, tool: Tool) {
    val pulse = LocalPulse.current
    val colors = MaterialTheme.colorScheme
    val loaded by remember(tool) { vm.entries.history(tool.name) }.collectAsState(null as List<Entry>?)
    val records = loaded.orEmpty()
    var query by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<Entry?>(null) }
    val visible = records.filter { it.input.contains(query, true) || it.result.contains(query, true) || it.tree.contains(query, true) }
    val today = LocalDate.now()
    val days = visible.groupBy { day(it.updated) }

    if (records.isNotEmpty()) {
        StepField(query, { query = it }, "Search history", search = true, trailing = {
            if (query.isNotEmpty()) IconButton(onClick = { pulse(Tick); query = "" }) {
                Icon(painterResource(R.drawable.ph_x_bold), "Clear search", Modifier.size(20.dp))
            }
        })
        Row(Modifier.fillMaxWidth().padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(if (visible.size == 1) "1 saved" else "${visible.size} saved", Modifier.weight(1f),
                style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
            TextButton(onClick = { pulse(Tick); selected = null; confirm = true }) { Text("Clear all") }
        }
    }

    if (loaded != null && visible.isEmpty()) Column(Modifier.fillMaxWidth().padding(top = 64.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.size(112.dp).background(tool.tint, RoundedCornerShape(44.dp, 44.dp, 44.dp, 12.dp)),
            contentAlignment = Alignment.Center) {
            Icon(painterResource(tool.symbol), null, Modifier.size(64.dp), tint = Ink)
        }
        Text(if (records.isEmpty()) "Nothing here yet" else "No matches", Modifier.padding(top = 10.dp),
            style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Medium)
        Text(if (records.isEmpty()) "What you make with ${tool.title} is saved here." else "Try a different word.",
            color = colors.onSurfaceVariant)
    }

    LazyColumn(contentPadding = PaddingValues(bottom = 100.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        days.forEach { (date, entries) ->
            item(key = date.toString()) {
                Text(heading(date, today), Modifier.animateItem().padding(start = 4.dp, top = 14.dp, bottom = 6.dp),
                    style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium)
            }
            items(entries, key = { it.id }) { item ->
                val source = remember { MutableInteractionSource() }
                val top = if (item == entries.first()) 28.dp else 8.dp
                val bottom = if (item == entries.last()) 28.dp else 8.dp
                Box(Modifier.animateItem(fadeInSpec = tween(220), placementSpec = spring(.8f, 420f), fadeOutSpec = tween(130))) {
                    HistoryCard(tool, item, Modifier.springPress(source, .97f)
                        .background(colors.surfaceContainerHigh, RoundedCornerShape(top, top, bottom, bottom))
                        .clickable(source, indication = null, role = Role.Button) { pulse(Tick); vm.go(Page.Editor, tool, item) }
                    ) { pulse(Tick); selected = item; confirm = true }
                }
            }
        }
    }

    if (confirm) AlertDialog(onDismissRequest = { confirm = false },
        title = { Text(if (selected == null) "Delete all ${tool.title} history?" else "Delete this entry?") },
        confirmButton = { TextButton(onClick = { pulse(Confirm); vm.delete(selected); confirm = false }) { Text("Delete") } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } })
}

/** Each tool previews what matters for it: progress, task count, the time, or the reading. */
@Composable
private fun HistoryCard(tool: Tool, item: Entry, modifier: Modifier, delete: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val steps = remember(item.tree) { item.steps() }
    Row(modifier.fillMaxWidth().padding(start = 14.dp, top = 14.dp, bottom = 14.dp, end = 4.dp)) {
        Box(Modifier.size(46.dp).background(tool.tint, RoundedCornerShape(18.dp, 18.dp, 18.dp, 6.dp)),
            contentAlignment = Alignment.Center) {
            Icon(painterResource(tool.symbol), null, Modifier.size(26.dp), tint = Ink)
        }
        Column(Modifier.weight(1f).padding(start = 14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(item.input.trim().replace('\n', ' '), maxLines = 2, overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium)
            when (tool) {
                Tool.Tasks -> {
                    val all = steps.flatMap(::leaves)
                    val done = all.count(Step::done)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        LinearProgressIndicator(progress = { done.toFloat() / all.size.coerceAtLeast(1) },
                            modifier = Modifier.weight(1f).height(8.dp), trackColor = colors.surfaceContainerHighest)
                        Text("$done of ${all.size}", Modifier.padding(start = 10.dp), style = MaterialTheme.typography.labelMedium)
                    }
                }
                Tool.Compiler -> Text(steps.joinToString(" · ") { it.text }, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                Tool.Estimator -> Text(item.result.trim(), Modifier.background(tool.tint, CircleShape)
                    .padding(horizontal = 12.dp, vertical = 5.dp), maxLines = 1, overflow = TextOverflow.Ellipsis,
                    color = Ink, style = MaterialTheme.typography.labelLarge)
                Tool.Judge -> Text(item.result.trim(), maxLines = 2, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
            }
            Text(if (tool == Tool.Compiler) "${steps.size} ${if (steps.size == 1) "task" else "tasks"} · ${time(item.updated)}"
                else time(item.updated), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
        IconButton(onClick = delete) {
            Icon(painterResource(R.drawable.ph_trash_bold), "Delete", Modifier.size(20.dp), tint = colors.onSurfaceVariant)
        }
    }
}
