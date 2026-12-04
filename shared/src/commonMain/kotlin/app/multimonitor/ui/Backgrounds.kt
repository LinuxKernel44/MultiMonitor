package app.multimonitor.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.random.Random

/** Natural backgrounds, all painted in code (no image assets). Each has a night palette (dark theme) and a day palette. */
enum class Scene(val id: String, val title: String) {
    Classic("classic", "Classic"),
    Mountains("mountains", "Mountain lake"),
    Aurora("aurora", "Aurora"),
    Forest("forest", "Misty forest"),
    Ocean("ocean", "Ocean sunset"),
    Dunes("dunes", "Desert dunes"),
    Hills("hills", "Green hills");

    companion object {
        fun of(id: String): Scene = entries.firstOrNull { it.id == id } ?: Mountains
    }
}

fun DrawScope.drawScene(scene: Scene, dark: Boolean) {
    when (scene) {
        Scene.Classic -> classic(dark)
        Scene.Mountains -> mountains(dark)
        Scene.Aurora -> aurora(dark)
        Scene.Forest -> forest(dark)
        Scene.Ocean -> ocean(dark)
        Scene.Dunes -> dunes(dark)
        Scene.Hills -> hills(dark)
    }
    // Keep text readable on top of any scene.
    drawRect(if (dark) Color(0x30000000) else Color(0x1FFFFFFF))
}

private fun c(argb: Long) = Color(argb)

private fun DrawScope.sky(a: Color, b: Color, c: Color, endY: Float = size.height) =
    drawRect(Brush.verticalGradient(listOf(a, b, c), 0f, endY))

/** Radial glow + disc: sun or moon. */
private fun DrawScope.orb(cx: Float, cy: Float, r: Float, core: Color, glow: Color) {
    drawCircle(Brush.radialGradient(listOf(glow, Color.Transparent), Offset(cx, cy), r * 5f), r * 5f, Offset(cx, cy))
    drawCircle(core, r, Offset(cx, cy))
}

/** A filled terrain silhouette. [sharp] gives peaks (mountains), otherwise smooth swells (dunes, hills). */
private fun DrawScope.ridge(base: Float, amp: Float, seed: Int, top: Color, bottom: Color = top, sharp: Boolean = false, freq: Float = 1f) {
    val r = Random(seed)
    val p1 = r.nextFloat() * 6.28f; val p2 = r.nextFloat() * 6.28f; val p3 = r.nextFloat() * 6.28f
    val f1 = (2.2f + r.nextFloat() * 1.5f) * freq
    val path = Path().apply { moveTo(0f, size.height) }
    val step = size.width / 90f
    var x = 0f
    while (x <= size.width + step) {
        val t = x / size.width * (2f * PI.toFloat())
        val v = if (sharp) (1f - abs(sin(t * f1 * 0.35f + p1))) * 0.6f + sin(t * f1 * 1.2f + p2) * 0.2f + sin(t * f1 * 2.6f + p3) * 0.08f
        else sin(t * f1 * 0.3f + p1) * 0.6f + sin(t * f1 * 0.8f + p2) * 0.3f + sin(t * f1 * 1.5f + p3) * 0.1f
        path.lineTo(x, base - amp * v)
        x += step
    }
    path.lineTo(size.width, size.height); path.close()
    drawPath(path, Brush.verticalGradient(listOf(top, bottom), base - amp, size.height))
}

private fun DrawScope.haze(y: Float, h: Float, color: Color) =
    drawRect(Brush.verticalGradient(listOf(Color.Transparent, color, Color.Transparent), y - h, y + h), Offset(0f, y - h), Size(size.width, h * 2))

private fun DrawScope.stars(count: Int, maxY: Float, seed: Int) {
    val r = Random(seed)
    repeat(count) {
        val a = 0.25f + r.nextFloat() * 0.65f
        drawCircle(Color.White.copy(alpha = a), 0.6f + r.nextFloat() * 1.6f, Offset(r.nextFloat() * size.width, r.nextFloat() * maxY))
    }
}

// ───────────────────────── scenes ─────────────────────────

private fun DrawScope.classic(dark: Boolean) {
    if (dark) {
        drawRect(Brush.linearGradient(listOf(c(0xFF0B1020), c(0xFF141B34), c(0xFF0E2A2E)), Offset.Zero, Offset(size.width, size.height)))
        drawCircle(c(0x663D5AFE), size.minDimension * 0.55f, Offset(size.width * 0.15f, size.height * 0.2f))
        drawCircle(c(0x5500BFA5), size.minDimension * 0.5f, Offset(size.width * 0.9f, size.height * 0.55f))
        drawCircle(c(0x44FF4081), size.minDimension * 0.45f, Offset(size.width * 0.3f, size.height * 0.95f))
    } else {
        drawRect(Brush.linearGradient(listOf(c(0xFFEAF0FF), c(0xFFF6EEFF), c(0xFFE6F7F4)), Offset.Zero, Offset(size.width, size.height)))
        drawCircle(c(0x553D5AFE), size.minDimension * 0.55f, Offset(size.width * 0.15f, size.height * 0.2f))
        drawCircle(c(0x4400BFA5), size.minDimension * 0.5f, Offset(size.width * 0.9f, size.height * 0.55f))
        drawCircle(c(0x33FF4081), size.minDimension * 0.45f, Offset(size.width * 0.3f, size.height * 0.95f))
    }
}

private fun DrawScope.mountains(dark: Boolean) {
    val w = size.width; val h = size.height
    if (dark) sky(c(0xFF0E1330), c(0xFF3B2A5E), c(0xFFB5586B), endY = h * 0.6f) else sky(c(0xFF7FB6EE), c(0xFFCFE6F7), c(0xFFFFE0BC), endY = h * 0.6f)
    if (dark) stars(70, h * 0.3f, 1)
    orb(w * 0.72f, h * 0.30f, w * 0.05f, if (dark) c(0xFFF3EEDD) else c(0xFFFFF6DA), if (dark) c(0x55C9B6FF) else c(0x66FFE2A8))
    val far = if (dark) listOf(c(0xFF5A4577), c(0xFF40305F), c(0xFF2A2048), c(0xFF171233)) else listOf(c(0xFFB8C8E6), c(0xFF8FA8CF), c(0xFF5F7FAE), c(0xFF3F5E8A))
    ridge(h * 0.50f, h * 0.14f, 11, far[0], far[0].copy(alpha = 0.7f), sharp = true)
    ridge(h * 0.56f, h * 0.15f, 23, far[1], far[1].copy(alpha = 0.7f), sharp = true)
    haze(h * 0.58f, h * 0.05f, if (dark) c(0x33B5586B) else c(0x55FFFFFF))
    ridge(h * 0.64f, h * 0.13f, 37, far[2], far[2], sharp = true)
    ridge(h * 0.72f, h * 0.10f, 41, far[3], far[3], sharp = true)
    // lake
    val lakeTop = h * 0.78f
    drawRect(Brush.verticalGradient(if (dark) listOf(c(0xFF3B2A5E), c(0xFF0E1330)) else listOf(c(0xFF9FC4E8), c(0xFF3F6D9C)), lakeTop, h), Offset(0f, lakeTop), Size(w, h - lakeTop))
    val r = Random(5)
    repeat(26) {
        val y = lakeTop + r.nextFloat() * (h - lakeTop); val len = w * (0.05f + r.nextFloat() * 0.2f); val x = r.nextFloat() * w
        drawLine(Color.White.copy(alpha = 0.05f + r.nextFloat() * 0.1f), Offset(x, y), Offset(x + len, y), 2f)
    }
    drawRect(Brush.verticalGradient(listOf(c(0x55FFD9A0), Color.Transparent), lakeTop, h * 0.92f), Offset(w * 0.62f, lakeTop), Size(w * 0.2f, h * 0.14f))
}

private fun DrawScope.aurora(dark: Boolean) {
    val w = size.width; val h = size.height
    if (dark) sky(c(0xFF040A1C), c(0xFF0A1F3A), c(0xFF0F3B3A), endY = h * 0.8f) else sky(c(0xFFB9DDF2), c(0xFFDDEFF6), c(0xFFF2F4EA), endY = h * 0.8f)
    if (dark) stars(160, h * 0.65f, 2)
    val ribbons = if (dark) listOf(c(0xFF2BFFA0), c(0xFF4DD0FF), c(0xFFB06CFF)) else listOf(c(0xFF6FE3B0), c(0xFF8AD8F5), c(0xFFD1A8F7))
    ribbons.forEachIndexed { i, col ->
        val base = h * (0.20f + 0.11f * i); val th = h * (0.16f + 0.03f * i)
        val top = Path(); val bottom = ArrayList<Offset>()
        val step = w / 60f; var x = 0f
        while (x <= w + step) {
            val t = x / w * 2f * PI.toFloat()
            val y = base + sin(t * (1.1f + i * 0.4f) + i * 1.7f) * h * 0.05f + sin(t * 3.1f + i) * h * 0.012f
            if (x == 0f) top.moveTo(x, y) else top.lineTo(x, y)
            bottom.add(Offset(x, y + th * (0.7f + 0.3f * sin(t * 2.3f + i * 2f))))
            x += step
        }
        for (p in bottom.asReversed()) top.lineTo(p.x, p.y)
        top.close()
        drawPath(top, Brush.verticalGradient(listOf(Color.Transparent, col.copy(alpha = if (dark) 0.55f else 0.45f), Color.Transparent), base - h * 0.06f, base + th + h * 0.04f))
    }
    val m = if (dark) listOf(c(0xFF0C2438), c(0xFF07131F)) else listOf(c(0xFF9FBCCB), c(0xFF6E8CA0))
    ridge(h * 0.80f, h * 0.12f, 61, m[0], sharp = true)
    ridge(h * 0.90f, h * 0.09f, 67, m[1], sharp = true)
}

private fun DrawScope.forest(dark: Boolean) {
    val w = size.width; val h = size.height
    if (dark) sky(c(0xFF0A171C), c(0xFF16302F), c(0xFF2E5A52), endY = h * 0.7f) else sky(c(0xFFBFE0D4), c(0xFFE4F1DF), c(0xFFF8F0D6), endY = h * 0.7f)
    orb(w * 0.28f, h * 0.2f, w * 0.045f, if (dark) c(0xFFEAF3E6) else c(0xFFFFF3C9), if (dark) c(0x44A9E0C8) else c(0x66FFE9A8))
    val cols = if (dark) listOf(c(0xFF2C5550), c(0xFF1F403F), c(0xFF142E2F), c(0xFF0B1D1F)) else listOf(c(0xFFA6CDB4), c(0xFF77AB8E), c(0xFF4C8466), c(0xFF2F5E47))
    val fog = if (dark) c(0x552E5A52) else c(0x88FFFFFF)
    val bases = listOf(0.52f, 0.64f, 0.78f, 0.95f); val sizes = listOf(0.10f, 0.15f, 0.22f, 0.32f)
    for (l in 0..3) {
        val r = Random(100 + l)
        val tw = w * (0.05f + l * 0.035f); val th = h * sizes[l]; val base = h * bases[l]
        // ground under the trees so layers never show gaps
        drawRect(cols[l], Offset(0f, base), Size(w, h - base))
        var x = -tw
        while (x < w + tw) {
            val hh = th * (0.7f + r.nextFloat() * 0.6f)
            val cx = x + tw / 2
            for (tier in 0..2) {
                val ty = base - hh * (tier * 0.28f); val tier_w = tw * (1f - tier * 0.25f)
                val p = Path().apply { moveTo(cx, ty - hh * 0.5f); lineTo(cx - tier_w / 2, ty); lineTo(cx + tier_w / 2, ty); close() }
                drawPath(p, cols[l])
            }
            x += tw * (0.55f + r.nextFloat() * 0.25f)
        }
        if (l < 3) haze(base + h * 0.01f, h * 0.06f, fog)
    }
}

private fun DrawScope.ocean(dark: Boolean) {
    val w = size.width; val h = size.height; val hz = h * 0.55f
    if (dark) sky(c(0xFF140B2B), c(0xFF5B2A63), c(0xFFE0675A), endY = hz) else sky(c(0xFF7FB8E8), c(0xFFFFD6A5), c(0xFFFF9F78), endY = hz)
    if (dark) stars(60, hz * 0.6f, 3)
    orb(w * 0.5f, hz - h * 0.02f, w * 0.07f, if (dark) c(0xFFFFC38A) else c(0xFFFFF0C2), if (dark) c(0x77FF8A5C) else c(0x88FFD28A))
    drawRect(Brush.verticalGradient(if (dark) listOf(c(0xFF3A1D4F), c(0xFF0A0F2A)) else listOf(c(0xFF4C93C9), c(0xFF145A8C)), hz, h), Offset(0f, hz), Size(w, h - hz))
    // sun glitter
    val r = Random(9)
    var y = hz + h * 0.006f; var i = 0
    while (y < h && i < 60) {
        val k = (y - hz) / (h - hz)
        val len = w * (0.06f + 0.22f * k) * (0.5f + r.nextFloat())
        val cx = w * 0.5f + (r.nextFloat() - 0.5f) * w * 0.12f * (1f + k)
        drawLine((if (dark) c(0xFFFFC38A) else c(0xFFFFF0C2)).copy(alpha = (0.55f - 0.4f * k).coerceAtLeast(0.08f)), Offset(cx - len / 2, y), Offset(cx + len / 2, y), 2f + 3f * k)
        y += h * (0.007f + 0.012f * k); i++
    }
    // swell lines
    for (l in 0 until 7) {
        val base = hz + (h - hz) * (0.1f + l * 0.13f)
        val p = Path(); var x = 0f
        while (x <= w) { val yy = base + sin(x / w * 2f * PI.toFloat() * (2f + l * 0.5f) + l) * h * 0.006f * (1 + l * 0.4f); if (x == 0f) p.moveTo(x, yy) else p.lineTo(x, yy); x += w / 40f }
        drawPath(p, Color.White.copy(alpha = 0.10f), style = Stroke(1.5f + l * 0.4f))
    }
}

private fun DrawScope.dunes(dark: Boolean) {
    val w = size.width; val h = size.height
    if (dark) sky(c(0xFF0B0F2A), c(0xFF2A2350), c(0xFFB86B5A), endY = h * 0.62f) else sky(c(0xFF8FC9F0), c(0xFFFFE6B8), c(0xFFFFC98A), endY = h * 0.62f)
    if (dark) stars(110, h * 0.35f, 4)
    orb(w * 0.25f, h * 0.30f, w * 0.05f, if (dark) c(0xFFF4E8D0) else c(0xFFFFF4D6), if (dark) c(0x44E6C0A0) else c(0x77FFE0A0))
    val cols = if (dark) listOf(c(0xFF5A3A52), c(0xFF462C48), c(0xFF321F3C), c(0xFF211430)) else listOf(c(0xFFEBC08A), c(0xFFDB9D60), c(0xFFC47E48), c(0xFFA6603A))
    ridge(h * 0.62f, h * 0.07f, 71, cols[0], cols[0].copy(alpha = 0.85f), freq = 1.2f)
    ridge(h * 0.72f, h * 0.09f, 73, cols[1], cols[1].copy(alpha = 0.85f), freq = 0.9f)
    ridge(h * 0.83f, h * 0.10f, 79, cols[2], cols[2], freq = 0.8f)
    ridge(h * 0.94f, h * 0.08f, 83, cols[3], cols[3], freq = 0.7f)
}

private fun DrawScope.hills(dark: Boolean) {
    val w = size.width; val h = size.height
    if (dark) sky(c(0xFF0A1830), c(0xFF1D3B5C), c(0xFF4B7A8A), endY = h * 0.65f) else sky(c(0xFF7EC3F0), c(0xFFBFE4F8), c(0xFFEAF6F2), endY = h * 0.65f)
    if (dark) stars(90, h * 0.3f, 5)
    // clouds
    val r = Random(6)
    repeat(5) {
        val cx = r.nextFloat() * w; val cy = h * (0.08f + r.nextFloat() * 0.25f); val s = w * (0.08f + r.nextFloat() * 0.1f)
        val col = if (dark) Color.White.copy(alpha = 0.07f) else Color.White.copy(alpha = 0.75f)
        for (k in 0..3) drawCircle(col, s * (0.45f + 0.15f * (k % 2)), Offset(cx + (k - 1.5f) * s * 0.55f, cy + (k % 2) * s * 0.12f))
    }
    orb(w * 0.8f, h * 0.18f, w * 0.04f, if (dark) c(0xFFEFF3FF) else c(0xFFFFF6D0), if (dark) c(0x44B9C9FF) else c(0x66FFEFA8))
    val cols = if (dark) listOf(c(0xFF1E4A3A), c(0xFF163B30), c(0xFF0F2D26), c(0xFF0A211D)) else listOf(c(0xFF9CCB7A), c(0xFF74B05D), c(0xFF4E9448), c(0xFF357A3A))
    ridge(h * 0.58f, h * 0.08f, 91, cols[0], cols[0].copy(alpha = 0.9f), freq = 1.3f)
    ridge(h * 0.68f, h * 0.10f, 93, cols[1], cols[1], freq = 1.0f)
    ridge(h * 0.80f, h * 0.11f, 97, cols[2], cols[2], freq = 0.85f)
    ridge(h * 0.92f, h * 0.09f, 99, cols[3], cols[3], freq = 0.7f)
}
