package com.jyotishcalc.ui

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.PersistableBundle
import android.widget.Toast
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.jyotishcalc.data.ChartStyle
import com.jyotishcalc.engine.JulianDay
import com.jyotishcalc.engine.NatalChart
import com.jyotishcalc.engine.Varga
import com.jyotishcalc.engine.Vimshottari
import com.jyotishcalc.engine.formatDms
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant

private const val W = 1080
private const val CHART = 960f
private const val MARGIN = 60f

/**
 * Renders a shareable PNG: birth details, D1 and D9 charts, running dasha, small footer.
 * Uses the same drawing code as the screen; fixed light colours so it reads well in any chat app.
 */
internal fun renderShareImage(chart: NatalChart, style: ChartStyle, m: TextMeasurer, now: Instant = Instant.now()): ImageBitmap {
    val h = 2480
    val bmp = ImageBitmap(W, h)
    val colors = ChartColors(line = Color(0xFF5C5470), text = Color(0xFF1B1440), accent = Color(0xFFB4530F), muted = Color(0xFF6E6A7C))
    val b = chart.birth
    val zone = b.effectiveZone
    val labels = chart.grahas.mapValues { planetLabel(it.key, it.value.retrograde) }
    val running = Vimshottari.runningAt(chart.mahadashas, JulianDay.fromInstant(now), depth = 3)
    val moon = chart.moon

    CanvasDrawScope().draw(Density(1f, 1f), LayoutDirection.Ltr, Canvas(bmp), Size(W.toFloat(), h.toFloat())) {
        drawRect(Color.White)
        var y = MARGIN
        y += line(m, b.name, y, 54f, colors.text, FontWeight.Bold)
        y += line(m, "${b.localDateTime.toLocalDate()} ${b.localDateTime.toLocalTime()} (${Fmt.offset(b.instant.atZone(zone).offset.totalSeconds)}) · ${b.placeName}", y, 30f, colors.muted)
        y += line(m, "Lagna ${chart.lagna.display} ${formatDms(chart.ascendant)} · Moon ${moon.sign.display}, ${moon.nakshatra.display} ${moon.pada}", y, 30f, colors.text)
        y += 30f
        for (v in listOf(Varga.D1, Varga.D9)) {
            y += line(m, "${v.code} · ${v.title}", y, 32f, colors.accent, FontWeight.SemiBold)
            val vc = chart.varga(v)
            val left = (W - CHART) / 2
            inset(left, y, W - left - CHART, size.height - y - CHART) {
                drawChart(m, vc.lagna, vc.signs, labels, style, colors, v.code)
            }
            y += CHART + 40f
        }
        if (running.isNotEmpty()) {
            y += line(m, "Dasha now: " + running.joinToString(" / ") { it.lord.display } +
                " until ${Fmt.date(running.last().end, zone)}", y, 30f, colors.text)
        }
        line(m, "Made with Jyotish Calc · ${chart.config.ayanamsa.label} · Swiss Ephemeris", h - MARGIN - 30f, 24f, colors.muted)
    }
    return bmp
}

/** Draws one left-aligned line (wrapping if needed) and returns the height used plus spacing. */
private fun DrawScope.line(m: TextMeasurer, text: String, y: Float, px: Float, color: Color, weight: FontWeight = FontWeight.Normal): Float {
    val layout = m.measure(
        text, TextStyle(color = color, fontSize = px.sp, fontWeight = weight),
        constraints = Constraints(maxWidth = (W - 2 * MARGIN).toInt()), density = this,
    )
    drawText(layout, topLeft = Offset(MARGIN, y))
    return layout.size.height + px * 0.35f
}

object ShareActions {
    suspend fun shareImage(context: Context, image: ImageBitmap, name: String) {
        val file = withContext(Dispatchers.IO) {
            val dir = File(context.cacheDir, "share").apply { mkdirs() }
            dir.listFiles()?.forEach { it.delete() }           // keep only the latest share
            File(dir, "${safeName(name)}-kundli.png").also { f ->
                f.outputStream().use { image.asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        val send = Intent(Intent.ACTION_SEND)
            .setType("image/png")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(Intent.createChooser(send, "Share chart"))
    }

    fun copyText(context: Context, label: String, text: String) {
        val cm = context.getSystemService(ClipboardManager::class.java)
        val clip = ClipData.newPlainText(label, text)
        // Birth details are personal: keep them out of clipboard previews on Android 13+.
        if (Build.VERSION.SDK_INT >= 33) {
            clip.description.extras = PersistableBundle().apply { putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true) }
        }
        cm.setPrimaryClip(clip)
        if (Build.VERSION.SDK_INT < 33) Toast.makeText(context, "Copied", Toast.LENGTH_SHORT).show()
    }

    suspend fun write(context: Context, uri: Uri, bytes: ByteArray) = withContext(Dispatchers.IO) {
        context.contentResolver.openOutputStream(uri, "wt")?.use { it.write(bytes) }
            ?: error("Could not open the chosen file")
    }

    /** Reads a user-chosen file, refusing anything implausibly large for a backup. */
    suspend fun read(context: Context, uri: Uri, maxBytes: Int = 5 shl 20): ByteArray = withContext(Dispatchers.IO) {
        context.contentResolver.openInputStream(uri)?.use { input ->
            val out = java.io.ByteArrayOutputStream()
            val buf = ByteArray(16 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                out.write(buf, 0, n)
                require(out.size() <= maxBytes) { "File is too large to be a Jyotish Calc backup" }
            }
            out.toByteArray()
        } ?: error("Could not open the chosen file")
    }

    fun safeName(name: String) = name.replace(Regex("[^\\p{L}\\p{N}_-]+"), "-").trim('-').ifEmpty { "chart" }.take(40)

    fun generator(context: Context): String {
        val v = runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "?"
        val swe = runCatching { com.jyotishcalc.engine.SwissEph.version() }.getOrDefault("?")
        return "Jyotish Calc $v (Swiss Ephemeris $swe)"
    }
}
