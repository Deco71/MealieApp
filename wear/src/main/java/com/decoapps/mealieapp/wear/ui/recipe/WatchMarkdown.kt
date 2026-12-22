package com.decoapps.mealieapp.wear.ui.recipe

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BrokenImage
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.MaterialTheme
import coil3.compose.SubcomposeAsyncImage
import com.decoapps.mealieapp.shared.markdown.MarkdownStyle
import com.decoapps.mealieapp.shared.markdown.MdBlock
import androidx.compose.runtime.remember

/**
 * Where an image written in a recipe text is loaded from (through the phone),
 * or null to hide it. Null as a whole when the user keeps step images off.
 */
val LocalStepImageUrl = staticCompositionLocalOf<((String) -> String?)?> { null }

@Composable
fun watchMarkdownStyle(text: TextStyle = MaterialTheme.typography.bodyLarge): MarkdownStyle {
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val color = colors.onSurface
    return remember(colors, type, text) {
        MarkdownStyle(
            text = text.copy(color = color),
            headings = listOf(type.titleLarge, type.titleMedium, type.titleSmall).map { it.copy(color = color, fontWeight = FontWeight.SemiBold) },
            linkColor = colors.primary,
            codeBackground = colors.surfaceContainerHigh,
            accent = colors.primary,
            blockSpacing = 6.dp,
            linksClickable = false,
            tableAsCards = true,
        )
    }
}

/** Whether [block] is drawn: images only when the user turned them on. */
@Composable
fun isShown(block: MdBlock): Boolean = block !is MdBlock.Image || LocalStepImageUrl.current?.invoke(block.url) != null

/** One image, loaded through the phone (shrunk there) when it comes on screen. */
@Composable
fun WatchMarkdownImage(image: MdBlock.Image) {
    val url = LocalStepImageUrl.current?.invoke(image.url) ?: return
    val shape = RoundedCornerShape(12.dp)
    val placeholder = MaterialTheme.colorScheme.surfaceContainer
    SubcomposeAsyncImage(
        model = url,
        contentDescription = image.alt.ifBlank { null },
        contentScale = ContentScale.FillWidth,
        modifier = Modifier.fillMaxWidth().clip(shape),
        loading = { Box(Modifier.fillMaxWidth().height(90.dp).background(placeholder)) },
        error = {
            Box(Modifier.fillMaxWidth().height(48.dp).background(placeholder), contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.BrokenImage, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
    )
}
