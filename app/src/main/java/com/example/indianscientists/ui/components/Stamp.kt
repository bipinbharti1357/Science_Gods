package com.example.indianscientists.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.example.indianscientists.domain.model.Scientist
import com.example.indianscientists.ui.theme.LocalAppLanguage
import kotlin.math.roundToInt

/** The perforated edge of a postage stamp. India Post has honoured many of these scientists with one. */
private class StampShape(private val notch: Dp) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val radius = with(density) { notch.toPx() }
        val holes = Path()
        fun hole(x: Float, y: Float) = holes.addOval(Rect(Offset(x, y), radius))
        fun edge(length: Float, place: (Float) -> Unit) {
            val count = (length / (radius * 3.2f)).roundToInt().coerceAtLeast(2)
            for (i in 0..count) place(length * i / count)
        }
        edge(size.width) { hole(it, 0f); hole(it, size.height) }
        edge(size.height) { hole(0f, it); hole(size.width, it) }
        val sheet = Path().apply { addRect(Rect(Offset.Zero, size)) }
        return Outline.Generic(Path.combine(PathOperation.Difference, sheet, holes))
    }
}

private val stampShape = StampShape(3.dp)
private val paper = Color(0xFFFFFDF7)
private val ink = Color(0xFF13222A)

@Composable
fun StampPortrait(scientist: Scientist, width: Dp, modifier: Modifier = Modifier) {
    Column(
        modifier
            .width(width)
            .clip(stampShape)
            .background(paper)
            .padding(start = 9.dp, top = 9.dp, end = 9.dp, bottom = 5.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Portrait(scientist, Modifier.fillMaxWidth().aspectRatio(0.8f))
        Text(scientist.lifeYears, style = MaterialTheme.typography.labelSmall, color = ink, maxLines = 1)
    }
}

/** Falls back to the first letter of the name while loading, offline, or when there is no free portrait. */
@Composable
fun Portrait(scientist: Scientist, modifier: Modifier = Modifier) {
    val name = scientist.name[LocalAppLanguage.current]
    Box(modifier.background(MaterialTheme.colorScheme.secondaryContainer), contentAlignment = Alignment.Center) {
        Text(
            name.take(1),
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
        )
        AsyncImage(
            model = scientist.imageUrl.ifEmpty { null },
            contentDescription = name,
            contentScale = ContentScale.Crop,
            alignment = Alignment.TopCenter,
            modifier = Modifier.matchParentSize(),
        )
    }
}
