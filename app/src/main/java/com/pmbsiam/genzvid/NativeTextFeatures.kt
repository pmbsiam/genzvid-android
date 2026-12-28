package com.pmbsiam.genzvid

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.platform.LocalContext

import androidx.compose.foundation.text.ClickableText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp

/**
 * Native rich-text renderer for feed/channel post bodies.
 * Only HTTPS URLs are actionable; javascript:, intent:, file: and other schemes
 * remain ordinary text and are never handed to Android's URI handler.
 */
@Composable
internal fun PostRichText(
    text: String,
    color: Color,
    fontSize: TextUnit = 13.sp,
    maxLines: Int = Int.MAX_VALUE,
    modifier: Modifier = Modifier
) {
    val uriHandler = LocalUriHandler.current
    val urlRegex = Regex("https://[^\\s<>\"']+", RegexOption.IGNORE_CASE)
    val annotated = buildAnnotatedString {
        var cursor = 0
        urlRegex.findAll(text).forEach { match ->
            if (match.range.first > cursor) append(text.substring(cursor, match.range.first))
            val raw = match.value
            val clean = raw.trimEnd('.', ',', ';', ':', '!', '?', ')', ']', '}')
            val suffix = raw.removePrefix(clean)
            if (clean.startsWith("https://", ignoreCase = true) && clean.length > 8) {
                pushStringAnnotation(tag = "https-url", annotation = clean)
                pushStyle(SpanStyle(color = Color(0xFF80B9FF), fontWeight = FontWeight.Medium, textDecoration = TextDecoration.Underline))
                append(clean)
                pop()
                pop()
            } else {
                append(raw)
            }
            append(suffix)
            cursor = match.range.last + 1
        }
        if (cursor < text.length) append(text.substring(cursor))
    }
    ClickableText(
        text = annotated,
        modifier = modifier,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        style = androidx.compose.ui.text.TextStyle(color = color, fontSize = fontSize, lineHeight = (fontSize.value * 1.45f).sp),
        onClick = { offset ->
            annotated.getStringAnnotations("https-url", offset, offset).firstOrNull()?.let { annotation ->
                runCatching { uriHandler.openUri(annotation.item) }
            }
        }
    )
}


@Composable
internal fun EmailShareButton(title:String,description:String,shareUrl:String) {
    val context=LocalContext.current
    OutlinedButton(
        onClick={
            val body=listOf(description,shareUrl).filter { it.isNotBlank() }.joinToString("\n\n")
            val uri=Uri.Builder().scheme("mailto").path("")
                .appendQueryParameter("subject",title.ifBlank { "GEN Z VID" })
                .appendQueryParameter("body",body)
                .build()
            val send=Intent(Intent.ACTION_SENDTO,uri)
            if(send.resolveActivity(context.packageManager)!=null) context.startActivity(Intent.createChooser(send,"Share by email"))
            else Toast.makeText(context,"No email app is configured on this device.",Toast.LENGTH_LONG).show()
        },
        modifier=Modifier.fillMaxWidth()
    ) { Text("Share by email") }
}
