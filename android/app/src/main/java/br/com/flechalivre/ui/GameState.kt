package br.com.flechalivre.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import br.com.flechalivre.core.Piece
import br.com.flechalivre.core.Puzzle

/** Seta saindo do tabuleiro. */
class Fly(val piece: Piece, val start: Long, val duration: Long, val travel: Int)

/** Seta que bateu em outra e volta. */
class Bump(val piece: Piece, val start: Long, val steps: Int, val blocker: Int)

enum class TapResult { NONE, OUT, BLOCKED }

class GameState(val level: Int, val game: Int) {
    val puzzle = Puzzle.generate(level, game)
    val alive = mutableStateListOf<Piece>().apply { addAll(puzzle.pieces) }
    val flying = mutableStateListOf<Fly>()
    val bumps = mutableStateListOf<Bump>()
    private var occ = puzzle.occupancy(alive)

    var lives by mutableIntStateOf(MAX_LIVES)
    var hints by mutableIntStateOf(3)
    var hintId by mutableIntStateOf(-1)
    var finished by mutableStateOf<Boolean?>(null) // true = venceu, false = perdeu

    val total get() = puzzle.pieces.size

    fun occupied(x: Int, y: Int) = x in 0 until puzzle.w && y in 0 until puzzle.h && occ[y * puzzle.w + x] >= 0

    fun tap(cx: Int, cy: Int, now: Long): TapResult {
        if (finished != null) return TapResult.NONE
        if (cx !in 0 until puzzle.w || cy !in 0 until puzzle.h) return TapResult.NONE
        val id = occ[cy * puzzle.w + cx]
        if (id < 0) return TapResult.NONE
        val p = alive.first { it.id == id }
        if (bumps.any { it.piece.id == id }) return TapResult.NONE
        val steps = puzzle.stepsToBlock(p, occ)
        if (steps < 0) {
            alive.remove(p)
            occ = puzzle.occupancy(alive)
            if (hintId == id) hintId = -1
            val travel = puzzle.cellsToEdge(p) + p.len
            flying += Fly(p, now, 160L + 22L * travel, travel)
            if (alive.isEmpty()) finished = true
            return TapResult.OUT
        }
        bumps += Bump(p, now, steps, puzzle.blockerOf(p, occ))
        lives--
        if (lives <= 0) finished = false
        return TapResult.BLOCKED
    }

    fun useHint() {
        if (hints <= 0 || finished != null) return
        val free = alive.filter { puzzle.stepsToBlock(it, occ) < 0 }
        if (free.isEmpty()) return
        hintId = free.random().id
        hints--
    }

    /** Remove animações já concluídas. */
    fun prune(now: Long) {
        flying.removeAll { now - it.start > it.duration + 400 }
        bumps.removeAll { now - it.start > BUMP_MS }
    }

    val stars get() = lives.coerceIn(0, 3)

    companion object {
        const val MAX_LIVES = 3
        const val BUMP_MS = 380L
    }
}
