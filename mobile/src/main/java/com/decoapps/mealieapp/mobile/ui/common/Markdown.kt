package com.decoapps.mealieapp.mobile.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BrokenImage
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil3.compose.SubcomposeAsyncImage
import com.decoapps.mealieapp.shared.markdown.MarkdownStyle
import com.decoapps.mealieapp.shared.markdown.MdBlock
import com.decoapps.mealieapp.shared.markdown.mealieImagePath
import com.decoapps.mealieapp.shared.markdown.MarkdownText as SharedMarkdownText

/** The Mealie server address, to load the images written in recipe text. */
val LocalServerUrl = staticCompositionLocalOf<String?> { null }

/** Markdown from Mealie (steps, descriptions, notes), images included. */
@Composable
fun MarkdownText(
    markdown: String,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.bodyLarge,
    color: Color = Color.Unspecified,
) {
    SharedMarkdownText(markdown, markdownStyle(style, color), modifier) { MarkdownImage(it) }
}

@Composable
fun markdownStyle(style: TextStyle, color: Color = Color.Unspecified): MarkdownStyle {
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val textColor = color.takeOrElse { style.color.takeOrElse { colors.onSurface } }
    return MarkdownStyle(
        text = style.copy(color = textColor),
        headings = listOf(type.titleLarge, type.titleMedium, type.titleSmall).map {
            it.copy(color = textColor, fontWeight = FontWeight.SemiBold)
        },
        linkColor = colors.primary,
        codeBackground = colors.surfaceContainerHighest,
        accent = colors.primary,
    )
}

/**
 * One image of a recipe text, loaded on its own when it comes on screen.
 * Mealie's images go to the app's server address; others are loaded as they are.
 */
@Composable
private fun MarkdownImage(image: MdBlock.Image) {
    val server = LocalServerUrl.current
    val url = mealieImagePath(image.url, server)?.let { path -> server?.trimEnd('/')?.plus(path) }
        ?: image.url.takeIf { it.startsWith("https://") || it.startsWith("http://") }
    val shape = RoundedCornerShape(12.dp)
    SubcomposeAsyncImage(
        model = url,
        contentDescription = image.alt.ifBlank { null },
        contentScale = ContentScale.FillWidth,
        modifier = Modifier.fillMaxWidth().clip(shape),
        loading = { Box(Modifier.fillMaxWidth().height(180.dp).background(MaterialTheme.colorScheme.surfaceContainerHigh)) },
        error = {
            Row(
                Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.BrokenImage, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    image.alt.ifBlank { image.url.substringAfterLast('/') },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
    )
}
