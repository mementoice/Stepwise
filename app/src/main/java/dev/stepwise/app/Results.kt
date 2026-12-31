package dev.stepwise.app

import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp

private val Ink = Color(0xff192e27)

/**
 * The answer of the Compiler, Estimator or Judge, as a card built like a Magic ToDo card: a
 * header in the tool's own colour with its icon, and the answer below it on the card surface.
 */
@Composable
fun ResultCard(vm: AppModel, tool: Tool, entry: Entry, steps: List<Step>, modifier: Modifier = Modifier) {
    val pulse = LocalPulse.current
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val copyText = if (steps.isNotEmpty()) steps.joinToString("\n") { "• ${it.text}" } else entry.result.trim()
    val title = when (tool) {
        Tool.Compiler -> if (steps.size == 1) "1 task found" else "${steps.size} tasks found"
        Tool.Estimator -> "Estimated time"
        Tool.Judge -> "How it comes across"
        Tool.Tasks -> tool.title
    }
    // A short estimate is the whole answer, so it sits large in the header itself.
    val estimate = tool == Tool.Estimator && steps.isEmpty() && entry.result.trim().let { it.length <= 40 && '\n' !in it }
    val hasBody = steps.isNotEmpty() || (!estimate && entry.result.isNotBlank())

    Column(modifier.fillMaxWidth().padding(top = 8.dp)) {
        Column(Modifier.fillMaxWidth()
            .background(tool.tint, RoundedCornerShape(28.dp, 28.dp, if (hasBody) 0.dp else 28.dp, if (hasBody) 0.dp else 28.dp))
            .padding(start = 16.dp, end = 6.dp, top = 12.dp, bottom = if (estimate) 20.dp else 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(40.dp).background(Ink.copy(alpha = .1f), RoundedCornerShape(14.dp, 14.dp, 14.dp, 4.dp)),
                    contentAlignment = Alignment.Center) {
                    Icon(painterResource(tool.symbol), null, Modifier.size(24.dp), tint = Ink)
                }
                Text(title, Modifier.weight(1f).padding(horizontal = 12.dp), color = Ink,
                    style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Medium)
                IconButton(onClick = {
                    pulse(Tick)
                    clipboard.setText(AnnotatedString(copyText))
                    // Android 13 and later confirm a copy on their own.
                    if (Build.VERSION.SDK_INT < 33) Toast.makeText(context, "Copied", Toast.LENGTH_SHORT).show()
                }) {
                    Icon(painterResource(R.drawable.ph_clipboard_text_bold), "Copy result", Modifier.size(20.dp), tint = Ink.copy(alpha = .75f))
                }
            }
            if (estimate) SelectionContainer {
                Text(entry.result.trim().trim('"'), Modifier.padding(start = 4.dp, top = 14.dp, end = 10.dp), color = Ink,
                    style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.SemiBold)
            }
        }
        if (hasBody) Column(Modifier.fillMaxWidth()
            .background(colors.surfaceContainerHigh, RoundedCornerShape(0.dp, 0.dp, 28.dp, 28.dp))
            .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (steps.isNotEmpty()) {
                steps.forEachIndexed { index, step -> NumberedLine(index + 1, step.text) }
                Button(onClick = { pulse(Confirm); vm.addList(steps) }, enabled = !vm.busy,
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp).heightIn(min = 52.dp),
                    shape = RoundedCornerShape(18.dp), colors = ButtonDefaults.buttonColors(
                        containerColor = Ink, contentColor = tool.tint,
                        disabledContainerColor = Ink.copy(alpha = .7f), disabledContentColor = tool.tint)) {
                    Icon(painterResource(R.drawable.ph_magic_wand_duotone), null, Modifier.size(20.dp))
                    Text("Create Magic ToDo list", Modifier.padding(start = 10.dp), style = StepwiseType.titleMedium)
                }
            } else SelectionContainer { Markdown(entry.result) }
        }
    }
}

@Composable
private fun NumberedLine(number: Int, text: String) {
    val colors = MaterialTheme.colorScheme
    Row(verticalAlignment = Alignment.Top) {
        Box(Modifier.padding(top = 1.dp).size(26.dp).background(colors.surfaceContainerHighest, CircleShape),
            contentAlignment = Alignment.Center) {
            Text("$number", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Medium,
                color = colors.onSurfaceVariant)
        }
        Text(inline(text), Modifier.weight(1f).padding(start = 12.dp, top = 2.dp),
            style = MaterialTheme.typography.bodyLarge, color = colors.onSurface)
    }
}

/** One block of a small Markdown subset: headings, bullet and numbered lists, and paragraphs. */
private sealed interface Block {
    data class Heading(val text: String) : Block
    data class Bullet(val text: String, val marker: String) : Block
    data class Paragraph(val text: String) : Block
}

private val bulletLine = Regex("^\\s*[-*•+]\\s+(.*)")
private val numberLine = Regex("^\\s*(\\d{1,3})[.)]\\s+(.*)")
private val headingLine = Regex("^\\s*#{1,6}\\s+(.*)")

private fun blocks(raw: String): List<Block> {
    val text = raw.trim().removePrefix("```markdown").removePrefix("```").removeSuffix("```").trim()
    val out = mutableListOf<Block>()
    val paragraph = StringBuilder()
    fun flush() {
        if (paragraph.isNotBlank()) out += Block.Paragraph(paragraph.toString().trim())
        paragraph.clear()
    }
    for (line in text.lines()) {
        val heading = headingLine.find(line)
        val bullet = bulletLine.find(line)
        val number = numberLine.find(line)
        when {
            line.isBlank() -> flush()
            heading != null -> { flush(); out += Block.Heading(heading.groupValues[1].trim().trim('*')) }
            bullet != null -> { flush(); out += Block.Bullet(bullet.groupValues[1].trim(), "•") }
            number != null -> { flush(); out += Block.Bullet(number.groupValues[2].trim(), "${number.groupValues[1]}.") }
            else -> paragraph.append(if (paragraph.isEmpty()) line.trim() else " " + line.trim())
        }
    }
    flush()
    return out
}

/** Renders a model's answer with its structure: headings, lists, bold, italics and code. */
@Composable
fun Markdown(text: String, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val parsed = remember(text) { blocks(text) }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (block in parsed) when (block) {
            is Block.Heading -> Text(inline(block.text), Modifier.padding(top = 4.dp),
                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = colors.onSurface)
            is Block.Bullet -> Row {
                Text(block.marker, Modifier.widthIn(min = 22.dp), style = MaterialTheme.typography.bodyLarge,
                    color = colors.primary, fontWeight = FontWeight.Medium)
                Text(inline(block.text), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, color = colors.onSurface)
            }
            is Block.Paragraph -> Text(inline(block.text), style = MaterialTheme.typography.bodyLarge, color = colors.onSurface)
        }
    }
}

private val inlineToken = Regex("\\*\\*(.+?)\\*\\*|__(.+?)__|`([^`]+)`|(?<![\\w*])\\*(?!\\s)(.+?)(?<!\\s)\\*(?![\\w*])|(?<!\\w)_(?!\\s)(.+?)(?<!\\s)_(?!\\w)")

/** Bold, italic and code spans; the Markdown marks themselves are left out. */
private fun inline(text: String): AnnotatedString = buildAnnotatedString {
    var last = 0
    for (match in inlineToken.findAll(text)) {
        append(text.substring(last, match.range.first))
        val (bold, boldAlt, code, italic, italicAlt) = match.destructured
        when {
            bold.isNotEmpty() || boldAlt.isNotEmpty() -> withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(bold + boldAlt) }
            code.isNotEmpty() -> withStyle(SpanStyle(fontFamily = FontFamily.Monospace)) { append(code) }
            else -> withStyle(SpanStyle(fontStyle = FontStyle.Italic)) { append(italic + italicAlt) }
        }
        last = match.range.last + 1
    }
    append(text.substring(last))
}
