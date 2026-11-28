package br.com.flechalivre.core

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

const val LEVELS = 100
const val GAMES_PER_LEVEL = 5
const val TOTAL_GAMES = LEVELS * GAMES_PER_LEVEL

/** 0 = cima, 1 = direita, 2 = baixo, 3 = esquerda */
val DX = intArrayOf(0, 1, 0, -1)
val DY = intArrayOf(-1, 0, 1, 0)

/**
 * Uma seta em forma de caminho (pode dobrar). [cells] vai da cauda até a ponta (índices y*w+x).
 * Ao ser tocada, a ponta anda na direção [dir] e o corpo segue o mesmo trajeto, como uma cobrinha.
 * Ela sai se não houver nenhuma outra seta entre a ponta e a borda.
 */
data class Piece(val id: Int, val cells: List<Int>, val dir: Int, val w: Int) {
    val len get() = cells.size
    val hx get() = cells.last() % w
    val hy get() = cells.last() / w
    fun cx(i: Int) = cells[i] % w
    fun cy(i: Int) = cells[i] / w
}

/** [mask] marca as células que fazem parte do desenho (triângulo, bolha, blocos...). */
class Puzzle(val w: Int, val h: Int, val pieces: List<Piece>, val mask: BooleanArray) {

    /** Grade de ocupação: id da seta em cada célula, ou -1. */
    fun occupancy(alive: Collection<Piece>): IntArray {
        val g = IntArray(w * h) { -1 }
        for (p in alive) for (c in p.cells) g[c] = p.id
        return g
    }

    /**
     * Quantas células livres existem à frente da ponta antes de bater em outra seta.
     * Retorna -1 se o caminho até a borda estiver livre (a seta pode sair).
     */
    fun stepsToBlock(p: Piece, occ: IntArray): Int {
        var x = p.hx + DX[p.dir]
        var y = p.hy + DY[p.dir]
        var steps = 0
        while (x in 0 until w && y in 0 until h) {
            val o = occ[y * w + x]
            if (o != -1 && o != p.id) return steps
            steps++
            x += DX[p.dir]; y += DY[p.dir]
        }
        return -1
    }

    /** Id da seta que bloqueia [p], ou -1. */
    fun blockerOf(p: Piece, occ: IntArray): Int {
        val s = stepsToBlock(p, occ)
        if (s < 0) return -1
        return occ[(p.hy + DY[p.dir] * (s + 1)) * w + (p.hx + DX[p.dir] * (s + 1))]
    }

    /** Células da ponta até sair do tabuleiro. */
    fun cellsToEdge(p: Piece): Int = when (p.dir) {
        0 -> p.hy + 1
        1 -> w - p.hx
        2 -> h - p.hy
        else -> p.hx + 1
    }

    /** Quantas "rodadas" de setas livres são necessárias para limpar (profundidade das dependências). */
    fun depth(): Int {
        val alive = pieces.toMutableList()
        var rounds = 0
        while (alive.isNotEmpty()) {
            val occ = occupancy(alive)
            val free = alive.filter { stepsToBlock(it, occ) < 0 }
            if (free.isEmpty()) return Int.MAX_VALUE
            alive.removeAll(free)
            rounds++
        }
        return rounds
    }

    fun blockedAtStart(): Int {
        val occ = occupancy(pieces)
        return pieces.count { stepsToBlock(it, occ) >= 0 }
    }

    fun score() = depth() * 3 + blockedAtStart()

    companion object {
        data class Params(val w: Int, val h: Int, val fill: Double, val minLen: Int, val maxLen: Int)

        private fun progress(level: Int, game: Int) =
            ((level - 1) * GAMES_PER_LEVEL + game) / (TOTAL_GAMES - 1).toDouble()

        /** Dificuldade cresce do jogo 1 do nível 1 até o jogo 5 do nível 100: tabuleiros grandes, setas finas e longas. */
        fun params(level: Int, game: Int): Params {
            val t = progress(level, game)
            val w = 20 + (t * 18).roundToInt()               // 20 .. 38 colunas
            val h = (w * 1.35).roundToInt()                  // 27 .. 51 linhas
            val fill = 0.90 + 0.08 * t                       // 90% .. 98% do desenho ocupado
            val maxLen = 9 + (t * 9).roundToInt()            // 9 .. 18 células
            return Params(w, h, fill, 3, maxLen)
        }

        /** Formato do desenho: retângulo, triângulo, bolha, losango, blocos, coração, cruz, anel. */
        fun shapeOf(level: Int, game: Int): Int =
            if (level == 1 && game == 0) 0 else (((level - 1) * GAMES_PER_LEVEL + game) * 5 + level / 7) % SHAPES

        const val SHAPES = 8

        fun makeMask(shape: Int, w: Int, h: Int, rnd: Random): BooleanArray {
            val m = BooleanArray(w * h)
            val cx = (w - 1) / 2.0; val cy = (h - 1) / 2.0
            // bolha: raio varia com o ângulo
            val k1 = rnd.nextDouble(0.08, 0.16); val k2 = rnd.nextDouble(0.05, 0.12)
            val f1 = rnd.nextDouble(0.0, 6.28); val f2 = rnd.nextDouble(0.0, 6.28)
            val blockSize = 5 + rnd.nextInt(3)
            for (y in 0 until h) for (x in 0 until w) {
                val nx = (x - cx) / (w / 2.0); val ny = (y - cy) / (h / 2.0) // -1..1
                m[y * w + x] = when (shape) {
                    1 -> { // triângulo
                        val v = (y + 0.5) / h
                        abs(nx) <= v * 1.02
                    }
                    2 -> { // bolha irregular
                        val a = kotlin.math.atan2(ny, nx)
                        val r = 0.95 * (1 - k1 - k2 + k1 * sin(3 * a + f1) + k2 * cos(5 * a + f2))
                        sqrt(nx * nx + ny * ny) <= r + 0.02
                    }
                    3 -> abs(nx) + abs(ny) <= 1.04 // losango
                    4 -> { // blocos separados por corredores
                        val bx = x % (blockSize + 1); val by = y % (blockSize + 1)
                        bx != blockSize && by != blockSize
                    }
                    5 -> { // coração
                        val hx = nx * 1.15; val hy = -ny * 1.15 + 0.15
                        val q = hx * hx + hy * hy - 1
                        q * q * q - hx * hx * hy * hy * hy <= 0.02
                    }
                    6 -> abs(nx) <= 0.42 || abs(ny) <= 0.36 // cruz
                    7 -> { val d = sqrt(nx * nx + ny * ny); d <= 1.02 && d >= 0.34 } // anel
                    else -> true
                }
            }
            return m
        }

        /**
         * Gera o tabuleiro de forma determinística: primeiro cobre o desenho inteiro com caminhos
         * tortuosos; depois simula a solução de fora para dentro, decidindo qual ponta de cada
         * caminho vira a ponta da seta no momento em que ela consegue sair. Como a ordem simulada
         * é uma solução válida e tirar uma seta só libera espaço, qualquer ordem de setas livres
         * também leva à vitória.
         */
        fun generate(level: Int, game: Int): Puzzle {
            val pr = params(level, game)
            val t = progress(level, game)
            val shape = shapeOf(level, game)
            val mask = makeMask(shape, pr.w, pr.h, Random(level * 4099 + game * 61 + 3))
            // gera alguns candidatos e fica com o mais "travado"
            val candidates = 3 + (t * 5).toInt()
            var best: Puzzle? = null
            var bestScore = -1
            for (k in 0 until candidates) {
                val pz = build(pr, mask, Random(level * 7919 + game * 104729 + k * 31 + 17))
                val sc = pz.score()
                if (sc > bestScore) { best = pz; bestScore = sc }
            }
            return best!!
        }

        private fun build(pr: Params, mask: BooleanArray, rnd: Random): Puzzle {
            val w = pr.w; val h = pr.h
            val n = w * h
            val owner = IntArray(n) { -1 }
            val paths = ArrayList<ArrayList<Int>>()

            fun freeNb(c: Int): List<Int> {
                val r = ArrayList<Int>(4)
                val x = c % w; val y = c / w
                for (d in 0..3) {
                    val nx = x + DX[d]; val ny = y + DY[d]
                    if (nx in 0 until w && ny in 0 until h) {
                        val q = ny * w + nx
                        if (mask[q] && owner[q] == -1) r += q
                    }
                }
                return r
            }

            // 1) cobre o desenho com caminhos sinuosos
            val order = (0 until n).filter { mask[it] }.shuffled(rnd)
            for (start in order) {
                if (owner[start] != -1) continue
                val id = paths.size
                val path = arrayListOf(start); owner[start] = id
                val want = rnd.nextInt(pr.minLen, pr.maxLen + 1)
                var lastDir = -1
                var growFront = false
                var stuckBoth = 0
                while (path.size < want && stuckBoth < 2) {
                    val end = if (growFront) path.first() else path.last()
                    val nb = freeNb(end)
                    if (nb.isEmpty()) { growFront = !growFront; stuckBoth++; lastDir = -1; continue }
                    stuckBoth = 0
                    val straight = if (lastDir >= 0) {
                        val sx = end % w + DX[lastDir]; val sy = end / w + DY[lastDir]
                        nb.firstOrNull { it % w == sx && it / w == sy }
                    } else null
                    val nxt = if (straight != null && rnd.nextDouble() < 0.45) straight else nb.random(rnd)
                    lastDir = (0..3).first { nxt % w - end % w == DX[it] && nxt / w - end / w == DY[it] }
                    owner[nxt] = id
                    if (growFront) path.add(0, nxt) else path.add(nxt)
                }
                paths += path
            }
            // caminhos de 1 célula: junta na ponta de um vizinho, se der
            for (id in paths.indices) {
                val p = paths[id]
                if (p.size != 1) continue
                val c = p[0]
                val x = c % w; val y = c / w
                for (d in (0..3).shuffled(rnd)) {
                    val nx = x + DX[d]; val ny = y + DY[d]
                    if (nx !in 0 until w || ny !in 0 until h) continue
                    val q = ny * w + nx
                    val o = owner[q]
                    if (o < 0 || o == id || paths[o].size >= pr.maxLen + 3 || paths[o].size < 1) continue
                    val op = paths[o]
                    if (op.first() == q) { op.add(0, c); owner[c] = o; p.clear(); break }
                    if (op.last() == q) { op.add(c); owner[c] = o; p.clear(); break }
                }
                if (p.isNotEmpty()) { owner[c] = -1; p.clear() } // vira um buraco pequeno
            }

            // 2) simula a saída de fora para dentro e define a ponta de cada seta
            val alive = BooleanArray(n)
            for (c in 0 until n) alive[c] = owner[c] >= 0
            fun clearRay(c: Int, d: Int): Boolean {
                var x = c % w + DX[d]; var y = c / w + DY[d]
                while (x in 0 until w && y in 0 until h) {
                    if (alive[y * w + x]) return false
                    x += DX[d]; y += DY[d]
                }
                return true
            }
            fun dirFrom(prev: Int, head: Int) =
                (0..3).first { head % w - prev % w == DX[it] && head / w - prev / w == DY[it] }

            val result = ArrayList<Pair<List<Int>, Int>>() // (células cauda→ponta, direção)
            val open = paths.filter { it.isNotEmpty() }.map { ArrayList(it) }.toMutableList()
            while (open.isNotEmpty()) {
                // opções: (índice, células cauda→ponta, direção) com saída livre
                val opts = ArrayList<Triple<Int, List<Int>, Int>>()
                for ((i, p) in open.withIndex()) {
                    if (p.size == 1) {
                        for (d in 0..3) if (clearRay(p[0], d)) opts += Triple(i, p, d)
                        continue
                    }
                    val d1 = dirFrom(p[p.size - 2], p.last())
                    if (clearRay(p.last(), d1)) opts += Triple(i, p, d1)
                    val d0 = dirFrom(p[1], p[0])
                    if (clearRay(p[0], d0)) opts += Triple(i, p.reversed(), d0)
                }
                if (opts.isEmpty()) {
                    // travou: corta um caminho num ponto que tem saída livre
                    var done = false
                    loop@ for ((i, p) in open.withIndex()) for (k in 1 until p.size - 1) {
                        val c = p[k]
                        for ((prev, other) in listOf(p[k - 1] to (k + 1), p[k + 1] to (k - 1))) {
                            val d = dirFrom(prev, c)
                            if (!clearRay(c, d)) continue
                            val a = if (other > k) ArrayList(p.subList(0, k + 1)) else ArrayList(p.subList(k, p.size))
                            val b = if (other > k) ArrayList(p.subList(k + 1, p.size)) else ArrayList(p.subList(0, k))
                            open[i] = a; open += b
                            done = true
                            break@loop
                        }
                    }
                    if (!done) { // último recurso: solta uma célula da ponta de algum caminho
                        val p = open.first { it.size > 1 }
                        open += arrayListOf(p.removeAt(p.size - 1))
                    }
                    continue
                }
                val (i, cells, d) = opts.random(rnd)
                result += cells to d
                for (c in cells) alive[c] = false
                open.removeAt(i)
            }
            val pieces = result.mapIndexed { id, (cells, d) -> Piece(id, cells, d, w) }
            return Puzzle(w, h, pieces, mask)
        }
    }
}
