package com.tripqot.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.ClickableText
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage

private val IMAGE_LINE = Regex("""^!\[(.*?)\]\((\S+?)\)\s*$""")

/**
 * Web版の掲示板投稿(Markdown)を軽量に描画する。
 * 対応: 見出し(#/##/###)、太字、斜体、インラインコード、リンク、裸のURL、画像、箇条書き、番号付きリスト、引用。
 * 完全な CommonMark ではなく、実用上必要な範囲に限定した簡易レンダラ。
 */
@Composable
fun MarkdownText(
    text: String?,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.bodyMedium,
    color: Color = MaterialTheme.colorScheme.onSurface,
    onLinkClick: ((String) -> Unit)? = null,
) {
    if (text.isNullOrEmpty()) return
    val linkColor = MaterialTheme.colorScheme.primary
    Column(modifier = modifier.fillMaxWidth()) {
        text.replace("\r\n", "\n").split("\n").forEach { rawLine ->
            val line = rawLine.trimEnd()
            when {
                line.isBlank() -> Text("", style = style)
                line.startsWith("### ") -> Text(
                    text = inline(line.removePrefix("### "), color, linkColor),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = color,
                )
                line.startsWith("## ") -> Text(
                    text = inline(line.removePrefix("## "), color, linkColor),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = color,
                )
                line.startsWith("# ") -> Text(
                    text = inline(line.removePrefix("# "), color, linkColor),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = color,
                )
                line.startsWith("> ") -> Text(
                    text = inline(line.removePrefix("> "), color, linkColor),
                    style = style,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 8.dp),
                )
                line.startsWith("- ") || line.startsWith("* ") -> BulletLine(
                    content = inline(line.substring(2), color, linkColor),
                    style = style,
                    onLinkClick = onLinkClick,
                )
                Regex("""^\d+\.\s""").containsMatchIn(line) -> BulletLine(
                    content = inline(line.replaceFirst(Regex("""^\d+\.\s"""), ""), color, linkColor),
                    style = style,
                    onLinkClick = onLinkClick,
                )
                line.startsWith("![") -> {
                    val m = IMAGE_LINE.matchEntire(line)
                    if (m != null) {
                        MarkdownImage(url = m.groupValues[2], alt = m.groupValues[1], onLinkClick = onLinkClick)
                    } else {
                        InlineText(
                            annotated = inline(line, color, linkColor),
                            style = style,
                            color = color,
                            onLinkClick = onLinkClick,
                        )
                    }
                }
                else -> InlineText(
                    annotated = inline(line, color, linkColor),
                    style = style,
                    color = color,
                    onLinkClick = onLinkClick,
                )
            }
        }
    }
}

@Composable
private fun MarkdownImage(
    url: String,
    alt: String,
    onLinkClick: ((String) -> Unit)?,
) {
    AsyncImage(
        model = url,
        contentDescription = alt.ifBlank { null },
        contentScale = ContentScale.Crop,
        modifier = Modifier
            .fillMaxWidth()
            .height(220.dp)
            .then(if (onLinkClick != null) Modifier.clickable { onLinkClick(url) } else Modifier),
    )
}

@Composable
private fun BulletLine(
    content: AnnotatedString,
    style: TextStyle,
    onLinkClick: ((String) -> Unit)?,
) {
    Row(modifier = Modifier.padding(vertical = 1.dp)) {
        Text("・", style = style)
        InlineText(
            annotated = content,
            style = style,
            color = MaterialTheme.colorScheme.onSurface,
            onLinkClick = onLinkClick,
        )
    }
}

@Composable
private fun InlineText(
    annotated: AnnotatedString,
    style: TextStyle,
    color: Color,
    onLinkClick: ((String) -> Unit)?,
) {
    if (onLinkClick == null) {
        Text(text = annotated, style = style, color = color)
        return
    }
    ClickableText(
        text = annotated,
        style = style.copy(color = color),
        onClick = { offset ->
            annotated.getStringAnnotations(tag = "url", start = offset, end = offset)
                .firstOrNull()?.let { onLinkClick(it.item) }
        },
    )
}

/** インライン記法(太字/斜体/コード/リンク/打ち消し)を AnnotatedString へ変換する */
private fun inline(source: String, baseColor: Color, linkColor: Color): AnnotatedString =
    buildAnnotatedString {
        var i = 0
        while (i < source.length) {
            val rest = source.substring(i)
            when {
                rest.startsWith("**") -> {
                    val end = source.indexOf("**", i + 2)
                    if (end > i) {
                        withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                            append(source.substring(i + 2, end))
                        }
                        i = end + 2
                    } else {
                        append(source[i]); i++
                    }
                }
                rest.startsWith("`") -> {
                    val end = source.indexOf('`', i + 1)
                    if (end > i) {
                        withStyle(SpanStyle(fontFamily = FontFamily.Monospace, background = Color(0x22000000))) {
                            append(source.substring(i + 1, end))
                        }
                        i = end + 1
                    } else {
                        append(source[i]); i++
                    }
                }
                rest.startsWith("![") -> {
                    val close = source.indexOf(']', i + 2)
                    val open = if (close > i) source.indexOf('(', close) else -1
                    val end = if (open == close + 1) source.indexOf(')', open) else -1
                    if (close > i && open == close + 1 && end > open) {
                        val url = source.substring(open + 1, end)
                        pushStringAnnotation(tag = "url", annotation = url)
                        withStyle(SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline)) {
                            append(source.substring(i + 2, close))
                        }
                        pop()
                        i = end + 1
                    } else {
                        append(source[i]); i++
                    }
                }
                rest.startsWith("[") -> {
                    val close = source.indexOf(']', i + 1)
                    val open = if (close > i) source.indexOf('(', close) else -1
                    val end = if (open == close + 1) source.indexOf(')', open) else -1
                    if (close > i && open == close + 1 && end > open) {
                        val label = source.substring(i + 1, close)
                        val url = source.substring(open + 1, end)
                        pushStringAnnotation(tag = "url", annotation = url)
                        withStyle(SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline)) {
                            append(label)
                        }
                        pop()
                        i = end + 1
                    } else {
                        append(source[i]); i++
                    }
                }
                rest.startsWith("~~") -> {
                    val end = source.indexOf("~~", i + 2)
                    if (end > i) {
                        withStyle(SpanStyle(textDecoration = TextDecoration.LineThrough)) {
                            append(source.substring(i + 2, end))
                        }
                        i = end + 2
                    } else {
                        append(source[i]); i++
                    }
                }
                rest.startsWith("*") || rest.startsWith("_") -> {
                    val marker = source[i]
                    val end = source.indexOf(marker, i + 1)
                    if (end > i + 1) {
                        withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                            append(source.substring(i + 1, end))
                        }
                        i = end + 1
                    } else {
                        append(source[i]); i++
                    }
                }
                rest.startsWith("http://") || rest.startsWith("https://") -> {
                    var end = i
                    while (end < source.length && !source[end].isWhitespace() &&
                        source[end] != ')' && source[end] != '）' && source[end] != '<' && source[end] != '>'
                    ) {
                        end++
                    }
                    while (end > i && "、。,.!?;:".contains(source[end - 1])) end--
                    val url = source.substring(i, end)
                    pushStringAnnotation(tag = "url", annotation = url)
                    withStyle(SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline)) {
                        append(url)
                    }
                    pop()
                    i = end
                }
                else -> {
                    append(source[i]); i++
                }
            }
        }
    }
