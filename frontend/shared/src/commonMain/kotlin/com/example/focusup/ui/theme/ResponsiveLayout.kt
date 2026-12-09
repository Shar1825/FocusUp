package com.example.focusup.ui.theme

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Clasificación del ancho de ventana según las guías adaptativas de Material 3:
 * - COMPACTO: < 600 dp (Teléfonos)
 * - MEDIO: 600 dp a 840 dp (Tablets plegables / pantallas intermedias)
 * - EXPANDIDO: > 840 dp (Escritorio / Web / Pantallas anchas)
 */
enum class WindowSizeClass {
    COMPACTO,
    MEDIO,
    EXPANDIDO
}

data class WindowSizeInfo(
    val windowSizeClass: WindowSizeClass,
    val maxWidth: Dp,
    val maxHeight: Dp
) {
    val esCompacto: Boolean get() = windowSizeClass == WindowSizeClass.COMPACTO
    val esMedioOExpandido: Boolean get() = windowSizeClass != WindowSizeClass.COMPACTO
}

val LocalWindowSizeInfo = compositionLocalOf {
    WindowSizeInfo(WindowSizeClass.COMPACTO, 360.dp, 640.dp)
}

@Composable
fun ResponsiveLayout(
    content: @Composable BoxWithConstraintsScope.(WindowSizeInfo) -> Unit
) {
    BoxWithConstraints {
        val windowSizeClass = when {
            maxWidth < 600.dp -> WindowSizeClass.COMPACTO
            maxWidth <= 840.dp -> WindowSizeClass.MEDIO
            else -> WindowSizeClass.EXPANDIDO
        }
        val info = WindowSizeInfo(windowSizeClass, maxWidth, maxHeight)

        CompositionLocalProvider(LocalWindowSizeInfo provides info) {
            content(info)
        }
    }
}
