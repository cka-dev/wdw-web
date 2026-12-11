package net.winedownwednesday.web.composables

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.size.Scale
import com.mikepenz.markdown.m3.Markdown
import net.winedownwednesday.web.data.models.ContentBlock

/**
 * Emits each [ContentBlock] as an individual keyed item inside a parent [LazyColumn]
 * so long articles compose and measure lazily block-by-block instead of rendering
 * every Markdown/Image block eagerly in one Column.
 */
fun LazyListScope.blogContentBlocks(
    postId: String,
    blocks: List<ContentBlock>,
    horizontalPadding: Dp = 0.dp,
) {
    itemsIndexed(
        items = blocks,
        key = { index, block -> "${postId}_block_${index}_${block::class.simpleName}" },
        contentType = { _, block -> block::class.simpleName ?: "block" },
    ) { index, block ->
        Box(
            modifier = Modifier
                .widthIn(max = 800.dp)
                .fillMaxWidth()
                .padding(
                    start = horizontalPadding,
                    end = horizontalPadding,
                    top = if (index == 0) 0.dp else 24.dp,
                )
        ) {
            BlogBlockItem(block = block)
        }
    }
}

@Composable
fun BlogPostContent(
    blocks: List<ContentBlock>,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth()
            .background(MaterialTheme.colorScheme.background),
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        blocks.forEachIndexed { index, block ->
            key("block_${index}_${block::class.simpleName}") {
                BlogBlockItem(block = block)
            }
        }
    }
}

@Composable
fun BlogBlockItem(block: ContentBlock) {
    SelectionContainer {
    when (block) {
        is ContentBlock.Paragraph -> {
            Markdown(
                content = block.text,
                modifier = Modifier.fillMaxWidth()
            )
        }
        is ContentBlock.Heading -> {
            val style = when (block.level) {
                1 -> MaterialTheme.typography.displayMedium
                2 -> MaterialTheme.typography.headlineLarge
                3 -> MaterialTheme.typography.titleLarge
                else -> MaterialTheme.typography.titleMedium
            }
            Text(
                text = block.text,
                style = style,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(top = 32.dp, bottom = 8.dp)
            )
        }
        is ContentBlock.Image -> {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 16.dp)
            ) {
                WdwAsyncImage(
                    url = block.imageUrl,
                    contentDescription = block.caption,
                    decodeWidthPx = 1000,
                    decodeHeightPx = 562,
                    scale = Scale.FIT,
                    cacheTag = "blog1000",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .clip(RoundedCornerShape(12.dp)),
                )
                if (!block.caption.isNullOrBlank()) {
                    Text(
                        text = block.caption,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp),
                    )
                }
            }
        }
        is ContentBlock.Quote -> {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min)
                    .padding(vertical = 16.dp)
            ) {
                Box(
                    modifier = Modifier
                        .width(4.dp)
                        .fillMaxWidth()
                        .height(IntrinsicSize.Max)
                        .padding(vertical = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        color = WdwOrange,
                        modifier = Modifier.fillMaxWidth().fillMaxHeight()
                    ) {}
                }
                Text(
                    text = block.text,
                    style = MaterialTheme.typography.headlineSmall,
                    fontStyle = FontStyle.Italic,
                    fontWeight = FontWeight.Medium,
                    lineHeight = 36.sp,
                    modifier = Modifier.padding(start = 24.dp, end = 16.dp),
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f)
                )
            }
        }
        is ContentBlock.ListBlock -> {
            Column(
                modifier = Modifier.fillMaxWidth().padding(start = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                block.items.forEachIndexed { index, item ->
                    val prefix = if (block.ordered) "${index + 1}." else "•"
                    Row {
                        Text(
                            text = "$prefix ",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Bold,
                            color = WdwOrange
                        )
                        // Use Markdown here in case list items contain inner formatting (bold/links)
                        Markdown(
                            content = item,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
        is ContentBlock.Divider -> {
            HorizontalDivider(
                modifier = Modifier.padding(vertical = 24.dp),
                color = MaterialTheme.colorScheme.outlineVariant
            )
        }
        is ContentBlock.Code -> {
            val codeBody = block.code.ifBlank { block.text }
            if (codeBody.isNotBlank()) {
                // rememberScrollState() is backed by rememberSaveable, so horizontal code
                // scroll survives LazyColumn recycling inside keyed blogContentBlocks items.
                val codeScrollState = rememberScrollState()
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        if (!block.language.isNullOrBlank()) {
                            Text(
                                text = block.language.uppercase(),
                                style = MaterialTheme.typography.labelSmall,
                                color = WdwOrange,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(bottom = 8.dp)
                            )
                        }
                        Text(
                            text = codeBody,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontFamily = FontFamily.Monospace
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier
                                .wdwHorizontalScrollRegion()
                                .horizontalScroll(codeScrollState)
                        )
                    }
                }
            }
        }
        is ContentBlock.Unknown -> {
            val fallbackText = block.text?.trim()
            if (!fallbackText.isNullOrEmpty()) {
                Text(
                    text = fallbackText,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
    }
}
