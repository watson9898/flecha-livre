package br.com.flechalivre.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import br.com.flechalivre.core.DX
import br.com.flechalivre.core.DY
import br.com.flechalivre.core.Piece
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** Todas as setas na mesma cor escura: é isso que torna difícil achar a saída. */
val ArrowInk get() = if (ThemeState.dark) Color(0xFFE6E8F0) else Color(0xFF23263A)
val ArrowBlocked get() = if (ThemeState.dark) Color(0xFFFF5A5F) else Color(0xFFE5383B)
val ArrowHint get() = if (ThemeState.dark) Color(0xFF3DDC84) else Color(0xFF1FAA59)
val BoardBg get() = if (ThemeState.dark) Color(0xFF1B1E2A) else Color(0xFFFFFFFF)

private class Layout(val ox: Float, val oy: Float, val c: Float)

/** Zoom e deslocamento do tabuleiro (pinça para ampliar, arrastar para mover). */
class ZoomState {
    var scale by mutableFloatStateOf(1f)
    var pan by mutableStateOf(Offset.Zero)
    fun reset() { scale = 1f; pan = Offset.Zero }

    fun apply(centroid: Offset, panChange: Offset, zoom: Float, size: Size) {
        val newScale = (scale * zoom).coerceIn(1f, MAX_ZOOM)
        val z = newScale / scale
        val center = Offset(size.width / 2, size.height / 2)
        // mantém o ponto sob os dedos parado enquanto amplia
        var p = (centroid - center) * (1 - z) + pan * z + panChange
        val mx = (newScale - 1) * size.width / 2 + 40f
        val my = (newScale - 1) * size.height / 2 + 40f
        p = Offset(p.x.coerceIn(-mx, mx), p.y.coerceIn(-my, my))
        scale = newScale
        pan = if (newScale <= 1.001f) Offset.Zero else p
    }

    companion object { const val MAX_ZOOM = 5f }
}

private fun layout(w: Int, h: Int, size: Size, zoom: ZoomState): Layout {
    val pad = 10f
    val c0 = min((size.width - 2 * pad) / (w + 0.7f), (size.height - 2 * pad) / (h + 0.7f))
    val ox0 = (size.width - c0 * w) / 2
    val oy0 = (size.height - c0 * h) / 2
    val s = zoom.scale
    val cx = size.width / 2; val cy = size.height / 2
    return Layout(cx + (ox0 - cx) * s + zoom.pan.x, cy + (oy0 - cy) * s + zoom.pan.y, c0 * s)
}

@Composable
fun Board(state: GameState, zoom: ZoomState, modifier: Modifier, onTap: (TapResult) -> Unit) {
    var now by remember { mutableLongStateOf(0L) }
    LaunchedEffect(state) {
        while (true) withFrameMillis { now = it; state.prune(it) }
    }
    val pz = state.puzzle

    Canvas(
        modifier
            .pointerInput(state) {
                detectTransformGestures { centroid, pan, z, _ ->
                    zoom.apply(centroid, pan, z, Size(size.width.toFloat(), size.height.toFloat()))
                }
            }
            .pointerInput(state) {
                detectTapGestures { pos ->
                    val l = layout(pz.w, pz.h, Size(size.width.toFloat(), size.height.toFloat()), zoom)
                    // as linhas são finas: escolhe a célula com seta mais próxima do dedo
                    val gx = (pos.x - l.ox) / l.c - 0.5f
                    val gy = (pos.y - l.oy) / l.c - 0.5f
                    val reach = max(0.75f, 22f / l.c) // pelo menos ~22 px de tolerância
                    var best = -1; var bestD = Float.MAX_VALUE
                    val r = kotlin.math.ceil(reach).toInt()
                    val bx = kotlin.math.round(gx).toInt(); val by = kotlin.math.round(gy).toInt()
                    for (yy in by - r..by + r) for (xx in bx - r..bx + r) {
                        if (!state.occupied(xx, yy)) continue
                        val d = (xx - gx) * (xx - gx) + (yy - gy) * (yy - gy)
                        if (d < bestD) { bestD = d; best = yy * pz.w + xx }
                    }
                    if (best >= 0 && bestD <= reach * reach) onTap(state.tap(best % pz.w, best / pz.w, now))
                }
            }
    ) {
        val l = layout(pz.w, pz.h, size, zoom)
        val c = l.c
        val boardW = c * pz.w; val boardH = c * pz.h
        val m = c * 0.3f

        drawRoundRect(BoardBg, Offset(l.ox - m, l.oy - m), Size(boardW + 2 * m, boardH + 2 * m), CornerRadius(c * 0.4f))

        val bumping = state.bumps.associateBy { it.piece.id }
        val flashing = state.bumps.map { it.blocker }.toSet()
        val pulse = (sin(now / 150.0) * 0.5 + 0.5).toFloat()

        for (p in state.alive) {
            val b = bumping[p.id]
            var s = 0f
            if (b != null) {
                val ph = ((now - b.start).toFloat() / GameState.BUMP_MS).coerceIn(0f, 1f)
                s = (b.steps + 0.3f) * sin(PI * ph).toFloat()
            }
            val color = when {
                b != null || p.id in flashing -> ArrowBlocked
                p.id == state.hintId -> ArrowHint.copy(alpha = 0.55f + 0.45f * pulse)
                else -> ArrowInk
            }
            drawSnake(l, p, s, color)
        }

        // setas saindo: andam pelo próprio trajeto e somem na borda
        clipRect(l.ox - m, l.oy - m, l.ox + boardW + m, l.oy + boardH + m) {
            for (f in state.flying) {
                val t = ((now - f.start).toFloat() / f.duration).coerceIn(0f, 1f)
                drawSnake(l, f.piece, f.travel * (0.35f * t * t + 0.65f * t), ArrowInk)
            }
        }
        // pequeno estouro no ponto de saída
        for (f in state.flying) {
            val p = f.piece
            val edge = pz.cellsToEdge(p) - 0.5f
            val exitT = f.start + (f.duration * (edge / f.travel)).toLong()
            val e = (now - exitT).toFloat() / 350f
            if (e in 0f..1f) {
                val ex = l.ox + (p.hx + 0.5f + DX[p.dir] * edge) * c
                val ey = l.oy + (p.hy + 0.5f + DY[p.dir] * edge) * c
                val col = ArrowHint.copy(alpha = 1f - e)
                drawCircle(col, c * (0.15f + 0.6f * e), Offset(ex, ey), style = Stroke(c * 0.08f * (1 - e) + 1f))
                for (k in 0 until 6) {
                    val ang = k * PI / 3
                    val r = c * (0.25f + 0.7f * e)
                    drawCircle(col, c * 0.05f * (1 - e) + 1f,
                        Offset(ex + (r * cos(ang)).toFloat(), ey + (r * sin(ang)).toFloat()))
                }
            }
        }
    }
}

/**
 * Desenha a seta como uma linha fina que segue o caminho. [s] = quantas células ela já andou
 * para frente (o corpo segue o trajeto: células do corpo e depois o caminho reto da ponta).
 */
private fun DrawScope.drawSnake(l: Layout, p: Piece, s: Float, color: Color) {
    val c = l.c
    val n = p.len
    fun pt(u: Float): Offset {
        // u em [0, n-1] = corpo; acima disso, segue reto na direção da ponta
        val (gx, gy) = if (u <= n - 1) {
            val i = floor(u).toInt().coerceIn(0, n - 1)
            val j = (i + 1).coerceAtMost(n - 1)
            val f = u - i
            Pair(p.cx(i) + (p.cx(j) - p.cx(i)) * f, p.cy(i) + (p.cy(j) - p.cy(i)) * f)
        } else {
            val k = u - (n - 1)
            Pair(p.hx + DX[p.dir] * k, p.hy + DY[p.dir] * k)
        }
        return Offset(l.ox + (gx + 0.5f) * c, l.oy + (gy + 0.5f) * c)
    }

    val start = s
    val end = s + n - 1
    val path = Path()
    val p0 = pt(start)
    path.moveTo(p0.x, p0.y)
    var u = floor(start) + 1
    while (u < end) { val q = pt(u); path.lineTo(q.x, q.y); u += 1f }
    val head = pt(end)
    // termina a linha um pouco antes da ponta para a cabeça ficar afiada
    val dx = DX[p.dir].toFloat(); val dy = DY[p.dir].toFloat()
    path.lineTo(head.x - dx * c * 0.12f, head.y - dy * c * 0.12f)

    val sw = max(c * 0.10f, 1.6f)
    drawPath(path, color, style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round))

    // cabeça triangular pequena
    val tip = c * 0.26f + sw * 0.5f
    val half = c * 0.17f + sw * 0.6f
    val back = c * 0.12f
    val px = -dy; val py = dx
    val headPath = Path().apply {
        moveTo(head.x + dx * tip, head.y + dy * tip)
        lineTo(head.x - dx * back + px * half, head.y - dy * back + py * half)
        lineTo(head.x - dx * back - px * half, head.y - dy * back - py * half)
        close()
    }
    drawPath(headPath, color)
}
