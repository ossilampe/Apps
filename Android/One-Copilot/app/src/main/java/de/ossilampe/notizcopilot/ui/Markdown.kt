package de.ossilampe.notizcopilot.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp

/** Kleiner Markdown-Leser, damit Notizen auch ohne Server gestaltet erscheinen. HTML bleibt normaler Text. */
sealed interface Block {
    data class Heading(val level: Int, val text: String) : Block
    data class Paragraph(val text: String) : Block
    data class Bullet(val depth: Int, val mark: String, val text: String) : Block
    data class Quote(val text: String) : Block
    data class Code(val text: String) : Block
    data object Rule : Block
}

private val HEADING = Regex("(#{1,6})\\s+(.*?)\\s*#*")
private val BULLET = Regex("(\\s*)([-*+]|\\d{1,9}[.)])\\s+(?:\\[([ xX])]\\s+)?(.*)")
private val RULE = Regex("\\s*([-*_])(\\s*\\1){2,}\\s*")

fun markdown(text: String): List<Block> {
    val out = mutableListOf<Block>()
    val open = mutableListOf<String>()
    fun flush() { if (open.isNotEmpty()) out += Block.Paragraph(open.joinToString("\n")); open.clear() }
    val lines = text.replace("\r\n", "\n").split('\n')
    var i = 0
    while (i < lines.size) {
        val l = lines[i++]
        val heading = HEADING.matchEntire(l)
        val bullet = BULLET.matchEntire(l)
        when {
            l.trimStart().startsWith("```") -> {
                flush()
                val code = mutableListOf<String>()
                while (i < lines.size && !lines[i].trimStart().startsWith("```")) code += lines[i++]
                i++
                out += Block.Code(code.joinToString("\n"))
            }
            l.isBlank() -> flush()
            RULE.matches(l) -> { flush(); out += Block.Rule }
            heading != null -> { flush(); out += Block.Heading(heading.groupValues[1].length, heading.groupValues[2]) }
            bullet != null -> {
                flush()
                val (space, mark, box, rest) = bullet.destructured
                out += Block.Bullet((space.replace("\t", "    ").length / 2).coerceAtMost(6), when { box.isNotBlank() -> "☑"; box.isNotEmpty() -> "☐"; mark[0].isDigit() -> mark; else -> "•" }, rest)
            }
            l.startsWith(">") -> { flush(); out += Block.Quote(l.trimStart('>', ' ')) }
            l.trimStart().startsWith("|") -> { flush(); if (!l.all { it in "|-: " }) out += Block.Code(l.trim().trim('|').split('|').joinToString("  │  ") { it.trim() }) }
            else -> open += l.trimEnd()
        }
    }
    flush()
    return out
}

private val INLINE = Regex("`([^`\n]+)`|!?\\[([^\\]\n]*)]\\(([^)\\s]+)[^)\n]*\\)|\\*\\*([^\n]+?)\\*\\*|__([^\n]+?)__|~~([^\n]+?)~~|(?<![\\w*])\\*([^*\\s][^*\n]*?)\\*(?!\\w)|(?<![\\w_])_([^_\\s][^_\n]*?)_(?!\\w)")

fun inline(text: String, accent: Color, onLink: (String) -> Unit): AnnotatedString = buildAnnotatedString {
    fun add(s: String, depth: Int) {
        var at = 0
        if (depth < 4) for (m in INLINE.findAll(s)) {
            append(s.substring(at, m.range.first)); at = m.range.last + 1
            val g = m.groupValues
            when {
                g[1].isNotEmpty() -> withStyle(SpanStyle(fontFamily = FontFamily.Monospace)) { append(g[1]) }
                g[3].isNotEmpty() -> if (g[3].startsWith("https://", true) || g[3].startsWith("http://", true))
                    withLink(LinkAnnotation.Clickable(g[3], TextLinkStyles(SpanStyle(color = accent, textDecoration = TextDecoration.Underline))) { onLink(g[3]) }) { append(g[2].ifEmpty { g[3] }) }
                else append(g[2].ifEmpty { g[3] })
                g[4].isNotEmpty() || g[5].isNotEmpty() -> withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { add(g[4] + g[5], depth + 1) }
                g[6].isNotEmpty() -> withStyle(SpanStyle(textDecoration = TextDecoration.LineThrough)) { add(g[6], depth + 1) }
                else -> withStyle(SpanStyle(fontStyle = FontStyle.Italic)) { add(g[7] + g[8], depth + 1) }
            }
        }
        append(s.substring(at))
    }
    add(text, 0)
}

/** Text ohne Auszeichnung für die Vorschau in Listen. */
fun plain(s: String): String = s.replace(Regex("(?m)^#+\\s+"), "")
    .replace(Regex("(?m)^(\\s*)[-*+] \\[( |x|X)] ")) { it.groupValues[1] + if (it.groupValues[2] == " ") "☐ " else "☑ " }.replace(Regex("\\*\\*|__|`"), "").replace(Regex("(?<![\\w*])\\*(?=\\S)([^*\\n]+)(?<=\\S)\\*(?![\\w*])"), "$1").replace(Regex("!?\\[([^\\]]*)]\\([^)]*\\)"), "$1").trim()

@Composable
fun BlockView(b: Block) {
    val context = LocalContext.current
    val type = MaterialTheme.typography
    @Composable fun rich(s: String) = inline(s, MaterialTheme.colorScheme.onSurface) { context.openWeb(it) }
    when (b) {
        is Block.Heading -> Text(rich(b.text), Modifier.padding(top = 8.dp), style = when (b.level) { 1 -> type.titleLarge; 2 -> type.titleMedium; else -> type.titleSmall }, fontWeight = FontWeight.SemiBold)
        is Block.Paragraph -> Text(rich(b.text))
        is Block.Bullet -> Row(Modifier.padding(start = (b.depth * 16).dp), Arrangement.spacedBy(8.dp)) { Text(b.mark, color = MaterialTheme.colorScheme.onSurfaceVariant); Text(rich(b.text)) }
        is Block.Quote -> Text(rich(b.text), Modifier.padding(start = 14.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, fontStyle = FontStyle.Italic)
        is Block.Code -> Text(b.text, Modifier.fillMaxWidth().clip(RoundedCornerShape(7.dp)).background(MaterialTheme.colorScheme.surfaceVariant).horizontalScroll(rememberScrollState()).padding(10.dp),
            fontFamily = FontFamily.Monospace, style = type.bodyMedium, softWrap = false)
        Block.Rule -> HorizontalDivider(Modifier.padding(vertical = 6.dp))
    }
}
