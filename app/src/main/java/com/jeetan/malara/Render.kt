@file:OptIn(ExperimentalLayoutApi::class)

package com.jeetan.malara

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.ClickableText
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val INLINE = Regex("""(\*\*[^*\n]+\*\*|`[^`\n]+`|\*[^*\s][^*\n]*\*|\[[^\]\n]+\]\(https?://[^\s)]+\)|https?://[^\s<)]*[^\s<).,;:!?])""")
private val MD_LINK = Regex("""^\[([^\]]+)\]\((.+)\)$""")
private val LIST_LINE = Regex("^\\s*(?:[-*•]|(\\d+)[.)])\\s+(.*)")
private val HEAD_LINE = Regex("^#{1,6}\\s+(.*)")

fun inlineText(text: String): AnnotatedString = buildAnnotatedString {
    var last = 0
    for (m in INLINE.findAll(text)) {
        if (m.range.first > last) append(text.substring(last, m.range.first))
        val t = m.value
        if (t.startsWith("**")) {
            pushStyle(SpanStyle(fontWeight = FontWeight.Bold)); append(t.substring(2, t.length - 2)); pop()
        } else if (t[0] == '`') {
            pushStyle(SpanStyle(fontFamily = FontFamily.Monospace, background = Color(0x33000000)))
            append(t.substring(1, t.length - 1)); pop()
        } else if (t[0] == '*') {
            pushStyle(SpanStyle(fontStyle = FontStyle.Italic)); append(t.substring(1, t.length - 1)); pop()
        } else {
            var label = t
            var url = t
            if (t[0] == '[') {
                val mm = MD_LINK.find(t)
                if (mm != null) { label = mm.groupValues[1]; url = mm.groupValues[2] }
            }
            pushStringAnnotation("URL", url)
            pushStyle(SpanStyle(textDecoration = TextDecoration.Underline))
            append(label)
            pop(); pop()
        }
        last = m.range.last + 1
    }
    if (last < text.length) append(text.substring(last))
}

@Composable
fun RichText(a: AnnotatedString, fs: Float, color: Color, modifier: Modifier = Modifier, bold: Boolean = false) {
    val ctx = LocalContext.current
    ClickableText(
        text = a, modifier = modifier,
        style = TextStyle(color = color, fontSize = fs.sp, lineHeight = (fs * 1.55f).sp,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal),
        onClick = { off -> a.getStringAnnotations("URL", off, off).firstOrNull()?.let { openUrl(ctx, it.item) } }
    )
}

@Composable
fun Markdown(text: String, fs: Float, color: Color, onPreview: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        text.split("```").forEachIndexed { i, part ->
            if (i % 2 == 0) {
                if (part.isNotBlank()) MdBlock(part.trim(), fs, color)
            } else CodeBlock(part, fs, onPreview)
        }
    }
}

@Composable
fun MdBlock(text: String, fs: Float, color: Color) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        var kind = ""
        var n = 0
        text.split("\n").forEach { line ->
            val m = LIST_LINE.find(line)
            if (m != null) {
                val k = if (m.groupValues[1].isNotEmpty()) "ol" else "ul"
                if (k != kind) { kind = k; n = 0 }
                n++
                Row(Modifier.padding(start = 4.dp)) {
                    Text(if (k == "ol") "$n." else "•", color = color, fontSize = fs.sp,
                        modifier = Modifier.width(if (k == "ol") 26.dp else 18.dp))
                    RichText(inlineText(m.groupValues[2]), fs, color)
                }
            } else {
                kind = ""
                val h = HEAD_LINE.find(line)
                if (h != null) RichText(inlineText(h.groupValues[1]), fs * 1.05f, color, bold = true)
                else if (line.isNotBlank()) RichText(inlineText(line), fs, color)
            }
        }
    }
}

@Composable
fun CopyPill(text: String, label: String = "📋 Copy") {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var shown by remember { mutableStateOf(label) }
    Pill(shown, {
        shown = if (copyText(ctx, text)) "✅ Copy ho gaya" else "Copy nahi hua"
        scope.launch { delay(1500); shown = label }
    }, size = 12f, padH = 11, padV = 5)
}

@Composable
fun CodeBlock(part: String, fs: Float, onPreview: (String) -> Unit) {
    val ctx = LocalContext.current
    val lang = Regex("^([\\w+-]*)\\n").find(part)?.groupValues?.get(1) ?: ""
    val code = part.replace(Regex("^[\\w+-]*\\n"), "")
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0xCC0D0E11))) {
        FlowRow(
            Modifier.fillMaxWidth().background(Color(0x10FFFFFF)).padding(8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            CopyPill(code)
            if (lang.equals("html", ignoreCase = true)) {
                Pill("👁️ Preview", { onPreview(code) }, size = 12f, padH = 11, padV = 5)
                Pill("⬇️ Download", {
                    val ok = saveDownload(ctx, "website.html", "text/html", code.toByteArray())
                    Toast.makeText(ctx, if (ok) "Downloads mein save ho gaya" else "Save nahi hua", Toast.LENGTH_SHORT).show()
                }, size = 12f, padH = 11, padV = 5)
            }
        }
        Box(Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState()).horizontalScroll(rememberScrollState()).padding(12.dp)) {
            Text(code, color = Color(0xFFE8EAF0), fontSize = 13.sp, fontFamily = FontFamily.Monospace, softWrap = false)
        }
    }
}
