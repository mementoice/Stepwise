package dev.stepwise.app

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

private val Ink = Color(0xff192e27)

/** [label] is what the card shows; [text] is what lands in the input. */
private class Example(val label: String, val text: String = label)

private class Starter(val icon: Int, val tint: Color, val title: String, val line: String, val examples: List<Example>)

private fun starter(tool: Tool) = when (tool) {
    Tool.Tasks -> Starter(R.drawable.ph_magic_wand_duotone, Color(0xffc8ef99), "What feels too big?",
        "Add it and it gets broken into steps.",
        listOf(Example("Clean my room"), Example("Plan a weekend trip"), Example("Study for an exam")))
    Tool.Compiler -> Starter(R.drawable.ph_list_checks_duotone, Color(0xffdcd5ff), "Empty your head",
        "Messy notes become a task list.", listOf(
            Example("Errands for the week", "need milk and eggs, car service is due, call the bank about my card, return the parcel by Friday"),
            Example("Before a trip", "book tickets, find someone to water the plants, charge the power bank, pack medicines, print the hotel booking"),
            Example("Work brain dump", "reply to the client, slides due Thursday, fix the login bug, ask about leave, book a meeting room")))
    Tool.Estimator -> Starter(R.drawable.ph_timer_duotone, Color(0xffffdfad), "How long will it take?",
        "Get a quick, realistic time range.", listOf(
            Example("Deep clean a kitchen", "Deep clean a small kitchen, including the oven and fridge"),
            Example("Write a report", "Write a five page report. I have my notes but no outline yet"),
            Example("Cook dinner for six", "Cook a three course dinner for six people, shopping included")))
    Tool.Judge -> Starter(R.drawable.ph_chat_circle_text_duotone, Color(0xffbae7ed), "How does it sound?",
        "Check the tone before you reply or send.", listOf(
            Example("A short reply", "Fine. Do whatever you want."),
            Example("A work nudge", "Per my last email, I still need those numbers today."),
            Example("A cancelled plan", "No worries, I guess we can try another time.")))
}

@Composable
fun Suggestions(tool: Tool, pick: (String) -> Unit) {
    val pulse = LocalPulse.current
    val starter = remember(tool) { starter(tool) }
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().padding(top = 20.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.padding(bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(76.dp).background(starter.tint, RoundedCornerShape(30.dp, 30.dp, 30.dp, 8.dp)),
                contentAlignment = Alignment.Center) {
                Icon(painterResource(starter.icon), null, Modifier.size(44.dp), tint = Ink)
            }
            Column(Modifier.padding(start = 16.dp)) {
                Text(starter.title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Medium)
                Text(starter.line, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
            }
        }
        starter.examples.forEachIndexed { index, example ->
            val enter = remember { Animatable(0f) }
            LaunchedEffect(Unit) {
                delay(index * 60L)
                enter.animateTo(1f, spring(.65f, 380f))
            }
            val source = remember { MutableInteractionSource() }
            val top = if (index == 0) 28.dp else 8.dp
            val bottom = if (index == starter.examples.lastIndex) 28.dp else 8.dp
            Row(Modifier.fillMaxWidth()
                .graphicsLayer {
                    alpha = enter.value.coerceIn(0f, 1f)
                    translationY = (1f - enter.value) * 24.dp.toPx()
                }
                .springPress(source, .96f)
                .background(colors.surfaceContainerHigh, RoundedCornerShape(top, top, bottom, bottom))
                .clickable(source, indication = null, role = Role.Button) { pulse(Tick); pick(example.text) }
                .padding(horizontal = 18.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(example.label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium)
                    if (example.text != example.label) Text(example.text, maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                }
                Box(Modifier.size(34.dp).background(starter.tint, CircleShape), contentAlignment = Alignment.Center) {
                    Icon(painterResource(R.drawable.ph_arrow_up_right_bold), null, Modifier.size(16.dp), tint = Ink)
                }
            }
        }
    }
}
