package br.com.flechalivre.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import br.com.flechalivre.core.GAMES_PER_LEVEL
import br.com.flechalivre.core.LEVELS
import br.com.flechalivre.core.Store
import br.com.flechalivre.core.TOTAL_GAMES

/** Tema atual (claro/escuro). Lido nas cores abaixo, então trocar recompõe a tela toda. */
object ThemeState {
    var dark by mutableStateOf(false)
}

private fun pick(light: Long, dark: Long) = Color(if (ThemeState.dark) dark else light)

val Bg get() = pick(0xFFF1EFEA, 0xFF101219)
val Ink get() = pick(0xFF23263A, 0xFFE6E8F0)
val Sub get() = pick(0xFF6E7389, 0xFF9096AE)
val Card get() = pick(0xFFFFFFFF, 0xFF1B1E2A)
val Locked get() = pick(0xFFE3E0D8, 0xFF181A24)
val Faded get() = pick(0xFFB4B1A8, 0xFF464B60)
val Gold get() = pick(0xFFF2A900, 0xFFFFC23D)
val Accent get() = pick(0xFF23263A, 0xFFE6E8F0)
val OnAccent get() = pick(0xFFFFFFFF, 0xFF101219)
val TileA get() = pick(0xFF3A3F5C, 0xFF3A4060)
val TileB get() = pick(0xFF23263A, 0xFF2A2E46)

sealed interface Screen {
    data object Home : Screen
    data class Level(val level: Int) : Screen
    data class Play(val level: Int, val game: Int) : Screen
}

class Nav(val store: Store) {
    var screen by mutableStateOf<Screen>(Screen.Home)
    var version by mutableIntStateOf(0) // força recomposição após gravar estrelas
    var themeMode by mutableIntStateOf(store.themeMode) // 0 = sistema, 1 = claro, 2 = escuro

    fun cycleTheme() {
        themeMode = (themeMode + 1) % 3
        store.themeMode = themeMode
    }

    fun back(): Boolean {
        screen = when (val s = screen) {
            Screen.Home -> return false
            is Screen.Level -> Screen.Home
            is Screen.Play -> Screen.Level(s.level)
        }
        return true
    }
}

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (ThemeState.dark) darkColorScheme(primary = Accent, background = Bg, surface = Card)
        else lightColorScheme(primary = Accent, background = Bg, surface = Card),
        content = content
    )
}

@Composable
fun Root(nav: Nav) {
    Box(Modifier.fillMaxSize().background(Bg).safeDrawingPadding()) {
        when (val s = nav.screen) {
            Screen.Home -> HomeScreen(nav)
            is Screen.Level -> LevelScreen(nav, s.level)
            is Screen.Play -> key(s) { PlayScreen(nav, s.level, s.game) }
        }
    }
}

@Composable
private fun Stars(n: Int, size: Int = 14) {
    Row {
        repeat(3) { i ->
            Text(if (i < n) "★" else "☆", color = if (i < n) Gold else Faded, fontSize = size.sp)
        }
    }
}

@Composable
private fun HomeScreen(nav: Nav) {
    val store = nav.store
    nav.version
    val (nl, ng) = store.nextToPlay()
    val grid = rememberLazyGridState(initialFirstVisibleItemIndex = (nl - 1 - 10).coerceAtLeast(0))
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Box(Modifier.fillMaxWidth()) {
            Text("Flecha Livre", fontSize = 34.sp, fontWeight = FontWeight.Black,
                color = Ink, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
            TextButton(onClick = { nav.cycleTheme() }, modifier = Modifier.align(Alignment.CenterEnd)) {
                Text(
                    when (nav.themeMode) { 1 -> "☀"; 2 -> "☾"; else -> "◐" },
                    fontSize = 24.sp, color = Ink
                )
            }
        }
        Text("Toque nas setas com caminho livre. Sem anúncios.",
            color = Sub, fontSize = 13.sp,
            modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically) {
            Text("★ ${store.totalStars()} / ${TOTAL_GAMES * 3}", color = Gold, fontWeight = FontWeight.Bold)
            Button(onClick = { nav.screen = Screen.Play(nl, ng) },
                colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = OnAccent)) {
                Text("▶  Continuar  ·  Nível $nl  Jogo ${ng + 1}", fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.height(12.dp))
        LazyVerticalGrid(
            columns = GridCells.Fixed(5), state = grid,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(bottom = 16.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            items(LEVELS) { i ->
                val level = i + 1
                val open = store.levelUnlocked(level)
                val done = store.levelDone(level)
                Column(
                    Modifier.aspectRatio(0.85f).clip(RoundedCornerShape(14.dp))
                        .background(
                            when {
                                !open -> Brush.linearGradient(listOf(Locked, Locked))
                                done -> Brush.linearGradient(listOf(Color(0xFF1FAA59), Color(0xFF168A47)))
                                else -> Brush.linearGradient(listOf(TileA, TileB))
                            }
                        )
                        .clickable(enabled = open) { nav.screen = Screen.Level(level) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(if (open) "$level" else "🔒", color = if (open) Color.White else Faded,
                        fontSize = 20.sp, fontWeight = FontWeight.Black)
                    if (open) Text("★ ${store.levelStars(level)}/15", color = Color(0xFFFFD45C), fontSize = 10.sp)
                }
            }
        }
    }
}

@Composable
private fun LevelScreen(nav: Nav, level: Int) {
    val store = nav.store
    nav.version
    Column(Modifier.fillMaxSize().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = { nav.back() }) { Text("‹ Níveis") }
            Spacer(Modifier.weight(1f))
            Text("Nível $level", fontSize = 26.sp, fontWeight = FontWeight.Black, color = Ink)
            Spacer(Modifier.weight(1f))
            Spacer(Modifier.width(80.dp))
        }
        Spacer(Modifier.height(24.dp))
        for (g in 0 until GAMES_PER_LEVEL) {
            val open = store.unlocked(level, g)
            val st = store.stars(level, g)
            Row(
                Modifier.fillMaxWidth().padding(vertical = 6.dp).clip(RoundedCornerShape(16.dp))
                    .background(if (open) Card else Locked)
                    .clickable(enabled = open) { nav.screen = Screen.Play(level, g) }
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Jogo ${g + 1}", color = if (open) Ink else Faded,
                    fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.weight(1f))
                if (open) Stars(st, 20) else Text("🔒", fontSize = 18.sp)
            }
        }
        Spacer(Modifier.height(16.dp))
        Text(
            if (level < LEVELS) "Vença os 5 jogos para liberar o nível ${level + 1}." else "Último nível!",
            color = Sub, fontSize = 13.sp
        )
    }
}

@Composable
private fun PlayScreen(nav: Nav, level: Int, game: Int) {
    var attempt by remember { mutableIntStateOf(0) }
    val state = remember(attempt) { GameState(level, game) }
    val zoom = remember { ZoomState() }
    val haptic = LocalHapticFeedback.current
    val store = nav.store

    Column(Modifier.fillMaxSize().padding(12.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = { nav.back() }, contentPadding = PaddingValues(horizontal = 12.dp)) { Text("‹") }
            Spacer(Modifier.width(10.dp))
            Column {
                Text("Nível $level · Jogo ${game + 1}", color = Ink, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                val done = state.total - state.alive.size
                Text("$done / ${state.total} setas · ${done * 100 / state.total}%", color = Sub, fontSize = 12.sp)
            }
            Spacer(Modifier.weight(1f))
            Text(
                "♥".repeat(state.lives.coerceAtLeast(0)) + "♡".repeat(GameState.MAX_LIVES - state.lives.coerceAtLeast(0)),
                color = Color(0xFFE5383B), fontSize = 24.sp
            )
        }
        Text("Pinça para ampliar · arraste para mover", color = Sub, fontSize = 11.sp,
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp), textAlign = TextAlign.Center)
        Board(state, zoom, Modifier.weight(1f).fillMaxWidth()) { r ->
            when (r) {
                TapResult.OUT -> haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                TapResult.BLOCKED -> haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                TapResult.NONE -> {}
            }
            if (state.finished == true) {
                store.record(level, game, state.stars); nav.version++
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                onClick = { state.useHint() }, enabled = state.hints > 0 && state.finished == null,
                modifier = Modifier.weight(1f).height(52.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Color(0xFF101219))
            ) { Text("💡 Dica (${state.hints})", fontWeight = FontWeight.Bold) }
            OutlinedButton(onClick = { zoom.reset() }, enabled = zoom.scale > 1f,
                modifier = Modifier.height(52.dp), contentPadding = PaddingValues(horizontal = 14.dp)) {
                Text("⤢")
            }
            OutlinedButton(onClick = { attempt++; zoom.reset() }, modifier = Modifier.weight(1f).height(52.dp)) {
                Text("↻ Recomeçar")
            }
        }
    }

    // espera a última seta terminar de voar antes de mostrar o resultado
    val result = state.finished
    if (result != null && state.flying.isEmpty() && state.bumps.isEmpty()) {
        Dialog(onDismissRequest = {}) {
            Column(
                Modifier.clip(RoundedCornerShape(24.dp)).background(Card).padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (result) {
                    Text("Tabuleiro limpo!", fontSize = 26.sp, fontWeight = FontWeight.Black, color = Ink)
                    Spacer(Modifier.height(8.dp))
                    Stars(state.stars, 40)
                    Spacer(Modifier.height(18.dp))
                    val next = nextGame(level, game)
                    if (next != null) {
                        Button(onClick = { nav.screen = Screen.Play(next.first, next.second) },
                            modifier = Modifier.fillMaxWidth().height(50.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = OnAccent)) {
                            Text(if (next.first != level) "Nível ${next.first} ▶" else "Próximo jogo ▶", fontWeight = FontWeight.Bold)
                        }
                    } else {
                        Text("Você terminou os 100 níveis! 🏆", color = Gold, fontWeight = FontWeight.Bold)
                    }
                } else {
                    Text("Sem vidas!", fontSize = 26.sp, fontWeight = FontWeight.Black, color = Ink)
                    Spacer(Modifier.height(6.dp))
                    Text("Bateu 3 vezes em outra seta.", color = Sub)
                    Spacer(Modifier.height(18.dp))
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = { attempt++; zoom.reset() }, modifier = Modifier.fillMaxWidth().height(50.dp)) {
                    Text(if (result) "Jogar de novo" else "Tentar de novo")
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = { nav.back() }, modifier = Modifier.fillMaxWidth().height(50.dp)) {
                    Text("Voltar ao nível")
                }
            }
        }
    }
}

private fun nextGame(level: Int, game: Int): Pair<Int, Int>? = when {
    game + 1 < GAMES_PER_LEVEL -> level to game + 1
    level < LEVELS -> level + 1 to 0
    else -> null
}
