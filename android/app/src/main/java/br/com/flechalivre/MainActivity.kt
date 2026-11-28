package br.com.flechalivre

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import br.com.flechalivre.core.Store
import br.com.flechalivre.ui.AppTheme
import br.com.flechalivre.ui.Nav
import br.com.flechalivre.ui.Root
import br.com.flechalivre.ui.ThemeState

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val nav = Nav(Store(this))
        setContent {
            val dark = when (nav.themeMode) {
                1 -> false
                2 -> true
                else -> isSystemInDarkTheme()
            }
            ThemeState.dark = dark
            LaunchedEffect(dark) {
                val style = if (dark) SystemBarStyle.dark(Color.TRANSPARENT)
                else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }
            BackHandler(enabled = true) { if (!nav.back()) finish() }
            AppTheme { Root(nav) }
        }
    }
}
