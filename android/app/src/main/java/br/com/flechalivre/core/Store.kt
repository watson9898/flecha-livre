package br.com.flechalivre.core

import android.content.Context

/** Progresso local: estrelas (0..3) de cada um dos 500 jogos. 0 = ainda não vencido. */
class Store(context: Context) {
    private val prefs = context.getSharedPreferences("flecha_livre", Context.MODE_PRIVATE)
    private val stars = IntArray(TOTAL_GAMES)

    var sound: Boolean
        get() = prefs.getBoolean("vibrar", true)
        set(v) { prefs.edit().putBoolean("vibrar", v).apply() }

    /** 0 = seguir o sistema, 1 = claro, 2 = escuro */
    var themeMode: Int
        get() = prefs.getInt("tema", 0)
        set(v) { prefs.edit().putInt("tema", v).apply() }

    init {
        val s = prefs.getString("estrelas", "") ?: ""
        for (i in s.indices) if (i < TOTAL_GAMES) stars[i] = (s[i] - '0').coerceIn(0, 3)
    }

    fun index(level: Int, game: Int) = (level - 1) * GAMES_PER_LEVEL + game

    fun stars(level: Int, game: Int) = stars[index(level, game)]

    fun levelStars(level: Int) = (0 until GAMES_PER_LEVEL).sumOf { stars(level, it) }

    fun totalStars() = stars.sum()

    /** Um jogo libera quando o anterior foi vencido. O nível N+1 só abre depois dos 5 jogos do nível N. */
    fun unlocked(level: Int, game: Int): Boolean {
        val i = index(level, game)
        return i == 0 || stars[i - 1] > 0
    }

    fun levelUnlocked(level: Int) = unlocked(level, 0)

    fun levelDone(level: Int) = (0 until GAMES_PER_LEVEL).all { stars(level, it) > 0 }

    /** Primeiro jogo ainda não vencido (para o botão "Continuar"). */
    fun nextToPlay(): Pair<Int, Int> {
        val i = stars.indexOfFirst { it == 0 }.let { if (it < 0) TOTAL_GAMES - 1 else it }
        return (i / GAMES_PER_LEVEL + 1) to (i % GAMES_PER_LEVEL)
    }

    fun record(level: Int, game: Int, s: Int) {
        val i = index(level, game)
        if (s > stars[i]) {
            stars[i] = s
            prefs.edit().putString("estrelas", stars.joinToString("")).apply()
        }
    }
}
