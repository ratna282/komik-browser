package com.rafiramadhan.komikbrowser.ui.translator

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.rafiramadhan.komikbrowser.translator.TranslationBlock

@Composable
fun ComicOverlay(
    image: ImageBitmap,
    imageWidth: Int,
    imageHeight: Int,
    blocks: List<TranslationBlock>,
) {
    val ratio = if (imageWidth > 0 && imageHeight > 0) imageWidth.toFloat() / imageHeight else 1f
    Box(Modifier.fillMaxWidth().aspectRatio(ratio)) {
        Image(
            bitmap = image,
            contentDescription = "Pratinjau komik",
            contentScale = ContentScale.FillBounds,
            modifier = Modifier.matchParentSize(),
        )
        BoxWithConstraints(Modifier.matchParentSize()) {
            val scale = if (imageWidth > 0) maxWidth.value / imageWidth else 0f
            blocks.forEach { block ->
                val left = block.rect.left * scale
                val top = block.rect.top * scale
                val width = (block.rect.right - block.rect.left) * scale
                val height = (block.rect.bottom - block.rect.top) * scale
                if (width > 0f && height > 0f) {
                    Box(
                        modifier = Modifier
                            .offset(left.dp, top.dp)
                            .size(width.dp, height.dp)
                            .background(Color.White)
                            .padding(2.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                text = block.translated,
                                color = Color.Black,
                                textAlign = TextAlign.Center,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier
                                    .width(maxWidth)
                                    .testTag("translator-overlay-text"),
                            )
                        }
                    }
                }
            }
        }
    }
}
