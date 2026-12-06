package com.jyotishcalc.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import com.jyotishcalc.data.ChartStyle
import com.jyotishcalc.engine.Planet
import com.jyotishcalc.engine.Sign

/**
 * Draws a sign-based chart (any varga, or transits) in North or South Indian style.
 * [labels] are the per-planet texts (e.g. "Ju(R)"), [highlight] colours those planets.
 */
@Composable
fun ChartDiagram(
    lagna: Sign,
    signs: Map<Planet, Sign>,
    style: ChartStyle,
    modifier: Modifier = Modifier,
    labels: Map<Planet, String> = signs.keys.associateWith { it.short },
    centerTitle: String = "",
) {
    val measurer = rememberTextMeasurer()
    val line = MaterialTheme.colorScheme.outline
    val text = MaterialTheme.colorScheme.onSurface
    val accent = MaterialTheme.colorScheme.primary
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val description = buildString {
        append("${style.label} chart, ascendant ${lagna.display}. ")
        signs.entries.groupBy({ it.value }, { it.key }).forEach { (s, ps) ->
            append("${s.display}: ${ps.joinToString { it.display }}. ")
        }
    }
    Canvas(
        modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .semantics { contentDescription = description },
    ) {
        drawChart(measurer, lagna, signs, labels, style, ChartColors(line, text, accent, muted), centerTitle)
    }
}

/** Shared by the on-screen chart and the share image, so both always look identical. */
internal fun DrawScope.drawChart(
    m: TextMeasurer, lagna: Sign, signs: Map<Planet, Sign>, labels: Map<Planet, String>,
    style: ChartStyle, colors: ChartColors, centerTitle: String,
) {
    val bySign = Sign.entries.associateWith { s ->
        signs.filterValues { it == s }.keys.sortedBy { it.ordinal }.map { labels[it] ?: it.short }
    }
    when (style) {
        ChartStyle.NORTH -> drawNorth(m, lagna, bySign, colors)
        ChartStyle.SOUTH -> drawSouth(m, lagna, bySign, colors, centerTitle)
    }
}

internal data class ChartColors(val line: Color, val text: Color, val accent: Color, val muted: Color)

// House centres (planets) and sign-number anchors as fractions of the square, houses 1..12.
private val NORTH_PLANETS = listOf(
    0.50f to 0.24f, 0.25f to 0.09f, 0.09f to 0.25f, 0.25f to 0.50f, 0.09f to 0.75f, 0.25f to 0.91f,
    0.50f to 0.76f, 0.75f to 0.91f, 0.91f to 0.75f, 0.75f to 0.50f, 0.91f to 0.25f, 0.75f to 0.09f,
)
private val NORTH_NUMBERS = listOf(
    0.50f to 0.43f, 0.25f to 0.205f, 0.205f to 0.25f, 0.43f to 0.50f, 0.205f to 0.75f, 0.25f to 0.795f,
    0.50f to 0.57f, 0.75f to 0.795f, 0.795f to 0.75f, 0.57f to 0.50f, 0.795f to 0.25f, 0.75f to 0.205f,
)
private val NORTH_WIDTH = listOf(0.30f, 0.26f, 0.13f, 0.30f, 0.13f, 0.26f, 0.30f, 0.26f, 0.13f, 0.30f, 0.13f, 0.26f)

private fun DrawScope.drawNorth(m: TextMeasurer, lagna: Sign, bySign: Map<Sign, List<String>>, c: ChartColors) {
    val s = size.minDimension
    val stroke = Stroke(width = s / 260f)
    fun p(x: Float, y: Float) = Offset(x * s, y * s)
    drawRect(c.line, size = Size(s, s), style = stroke)
    drawLine(c.line, p(0f, 0f), p(1f, 1f), stroke.width)
    drawLine(c.line, p(1f, 0f), p(0f, 1f), stroke.width)
    drawLine(c.line, p(0.5f, 0f), p(1f, 0.5f), stroke.width)
    drawLine(c.line, p(1f, 0.5f), p(0.5f, 1f), stroke.width)
    drawLine(c.line, p(0.5f, 1f), p(0f, 0.5f), stroke.width)
    drawLine(c.line, p(0f, 0.5f), p(0.5f, 0f), stroke.width)

    val fontPx = s / 24f
    for (h in 1..12) {
        val sign = lagna.plus(h)
        val (nx, ny) = NORTH_NUMBERS[h - 1]
        centered(m, sign.number.toString(), p(nx, ny), TextStyle(color = c.muted, fontSize = (fontPx * 0.8f).toSp()), s)
        val names = bySign[sign].orEmpty().let { if (h == 1) listOf("Asc") + it else it }
        if (names.isEmpty()) continue
        val (px, py) = NORTH_PLANETS[h - 1]
        centered(
            m, names.joinToString(" "), p(px, py),
            TextStyle(color = c.text, fontSize = fontPx.toSp(), fontWeight = FontWeight.Medium, textAlign = TextAlign.Center),
            s, maxWidth = NORTH_WIDTH[h - 1] * s,
        )
    }
}

// South Indian: fixed signs, Pisces top-left, clockwise. (col, row) per sign index.
private val SOUTH_CELLS = listOf(
    1 to 0, 2 to 0, 3 to 0, 3 to 1, 3 to 2, 3 to 3, 2 to 3, 1 to 3, 0 to 3, 0 to 2, 0 to 1, 0 to 0,
)

private fun DrawScope.drawSouth(m: TextMeasurer, lagna: Sign, bySign: Map<Sign, List<String>>, c: ChartColors, title: String) {
    val s = size.minDimension
    val q = s / 4f
    val w = s / 260f
    drawRect(c.line, size = Size(s, s), style = Stroke(w))
    for (k in listOf(1, 3)) {
        drawLine(c.line, Offset(0f, k * q), Offset(s, k * q), w)
        drawLine(c.line, Offset(k * q, 0f), Offset(k * q, s), w)
    }
    drawLine(c.line, Offset(0f, 2 * q), Offset(q, 2 * q), w)
    drawLine(c.line, Offset(3 * q, 2 * q), Offset(s, 2 * q), w)
    drawLine(c.line, Offset(2 * q, 0f), Offset(2 * q, q), w)
    drawLine(c.line, Offset(2 * q, 3 * q), Offset(2 * q, s), w)

    val fontPx = s / 24f
    for (sign in Sign.entries) {
        val (col, row) = SOUTH_CELLS[sign.ordinal]
        val x0 = col * q
        val y0 = row * q
        val label = TextStyle(color = c.muted, fontSize = (fontPx * 0.75f).toSp())
        drawText(m.measure(sign.short, label, density = this), topLeft = Offset(x0 + q * 0.06f, y0 + q * 0.04f))
        if (sign == lagna) {
            drawLine(c.accent, Offset(x0 + q * 0.62f, y0), Offset(x0 + q, y0 + q * 0.38f), w * 2)
        }
        val names = bySign[sign].orEmpty().let { if (sign == lagna) listOf("Asc") + it else it }
        if (names.isNotEmpty()) {
            centered(
                m, names.joinToString(" "), Offset(x0 + q / 2, y0 + q * 0.58f),
                TextStyle(color = c.text, fontSize = fontPx.toSp(), fontWeight = FontWeight.Medium, textAlign = TextAlign.Center),
                s, maxWidth = q * 0.92f,
            )
        }
    }
    if (title.isNotEmpty()) {
        centered(m, title, Offset(s / 2, s / 2), TextStyle(color = c.accent, fontSize = (fontPx * 1.1f).toSp(),
            fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center), s, maxWidth = 2 * q * 0.9f)
    }
}

private fun DrawScope.centered(
    m: TextMeasurer, text: String, at: Offset, style: TextStyle, s: Float, maxWidth: Float = s,
) {
    val layout = m.measure(text, style, constraints = Constraints(maxWidth = maxWidth.toInt().coerceAtLeast(1)), density = this)
    drawText(layout, topLeft = Offset(at.x - layout.size.width / 2f, at.y - layout.size.height / 2f))
}
