package br.com.flechalivre

import br.com.flechalivre.core.GAMES_PER_LEVEL
import br.com.flechalivre.core.LEVELS
import br.com.flechalivre.core.Puzzle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AllGamesTest {
    /** Os 500 jogos: tirando sempre qualquer seta livre, o tabuleiro esvazia. */
    @Test
    fun allSolvableAndBlockedAtStart() {
        for (level in 1..LEVELS) for (game in 0 until GAMES_PER_LEVEL) {
            val pz = Puzzle.generate(level, game)
            val alive = pz.pieces.toMutableList()
            val occ = pz.occupancy(alive)
            val cells = occ.count { it >= 0 }
            val area = pz.mask.count { it }
            assertTrue("nivel $level jogo $game vazio demais ($cells de $area)", cells >= area * 0.80)
            val blockedAtStart = alive.count { pz.stepsToBlock(it, occ) >= 0 }
            assertTrue("nivel $level jogo $game sem setas bloqueadas", blockedAtStart >= 1)
            while (alive.isNotEmpty()) {
                val o = pz.occupancy(alive)
                val free = alive.firstOrNull { pz.stepsToBlock(it, o) < 0 }
                    ?: throw AssertionError("nivel $level jogo $game travou com ${alive.size} setas")
                alive.remove(free)
            }
        }
    }

    @Test
    fun deterministic() {
        val a = Puzzle.generate(37, 2).pieces
        val b = Puzzle.generate(37, 2).pieces
        assertEquals(a, b)
    }

    @Test
    fun printDifficulty() {
        for (level in listOf(1, 10, 25, 50, 75, 100)) {
            val t0 = System.nanoTime()
            val pz = Puzzle.generate(level, 4)
            val ms = (System.nanoTime() - t0) / 1_000_000
            val occ = pz.occupancy(pz.pieces)
            val blocked = pz.pieces.count { pz.stepsToBlock(it, occ) >= 0 }
            println("nivel $level: ${pz.w}x${pz.h}, ${pz.pieces.size} setas, $blocked bloqueadas, profundidade ${pz.depth()}, forma ${Puzzle.shapeOf(level, 4)}, ${ms} ms")
        }
    }
}
