package com.rafiramadhan.komikbrowser.ui.translator

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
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
    var peekOriginal by remember { mutableStateOf(false) }
    val bubbleShape = RoundedCornerShape(6.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(ratio)
            .testTag("comic-overlay")
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = {
                        peekOriginal = true
                        try {
                            tryAwaitRelease()
                        } finally {
                            peekOriginal = false
                        }
                    },
                )
            },
    ) {
        Image(
            bitmap = image,
            contentDescription = "Pratinjau komik",
            contentScale = ContentScale.FillBounds,
            modifier = Modifier.matchParentSize(),
        )
        BoxWithConstraints(Modifier.matchParentSize()) {
            val scale = if (imageWidth > 0) maxWidth.value / imageWidth else 0f
            if (!peekOriginal) {
                blocks.forEach { block ->
                    val left = block.rect.left * scale
                    val top = block.rect.top * scale
                    val width = (block.rect.right - block.rect.left) * scale
                    val height = (block.rect.bottom - block.rect.top) * scale
                    if (width > 0f && height > 0f) {
                        val bubblePadding = (minOf(width, height) * 0.04f).coerceIn(1f, 4f).dp
                        Box(
                            modifier = Modifier
                                .offset(left.dp, top.dp)
                                .size(width.dp, height.dp)
                                .shadow(elevation = 2.dp, shape = bubbleShape, clip = false)
                                .clip(bubbleShape)
                                .background(Color(0xFFFDFDFD).copy(alpha = 0.96f))
                                .border(1.dp, Color.Black.copy(alpha = 0.10f), bubbleShape)
                                .padding(bubblePadding),
                            contentAlignment = Alignment.Center,
                        ) {
                            BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text(
                                    text = block.translated,
                                    color = Color(0xFF111111),
                                    textAlign = TextAlign.Center,
                                    style = if (height >= 26f) {
                                        MaterialTheme.typography.bodyMedium
                                    } else {
                                        MaterialTheme.typography.bodySmall
                                    },
                                    modifier = Modifier
                                        .width(maxWidth)
                                        .testTag("translator-overlay-text"),
                                )
                            }
                        }
                    }
                }
            }
            Surface(
                color = Color.Black.copy(alpha = 0.55f),
                contentColor = Color.White,
                shape = RoundedCornerShape(50),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 6.dp)
                    .testTag("comic-overlay-peek-hint"),
            ) {
                Text(
                    if (peekOriginal) "Asli" else "Tahan untuk intip asli",
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                )
            }
        }
    }
}
