package com.loggym.ui.navigation

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.sp
import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.math.roundToInt

class RootNavigationLabelStyleTest {

    private val labels = listOf("Início", "Planos", "Estatísticas", "Histórico", "Ajustes")
    private val baseStyle = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = 0.5.sp)

    private fun simulatedWidthPx(text: String, style: TextStyle, scale: Float = 1f): Int {
        // Modelo aproximado de largura proporcional ao tamanho da fonte e letterSpacing.
        val charWidth = style.fontSize.value * 0.46f
        val tracking = style.letterSpacing.value.coerceAtLeast(0f)
        return ((text.length * charWidth + (text.length - 1).coerceAtLeast(0) * tracking) * scale).roundToInt()
    }

    @Test
    fun keepsOriginalStyleWhenWidthIsGenerous() {
        val resolved = resolveNavBarLabelStyle(
            baseStyle = baseStyle,
            labels = labels,
            availableWidthPx = 90,
            measureWidth = { text, style -> simulatedWidthPx(text, style) },
        )
        assertEquals(12.sp, resolved.fontSize)
        assertEquals(0.5.sp, resolved.letterSpacing)
    }

    @Test
    fun tightensLetterSpacingBeforeReducingFontSizeOnGalaxyS23Width() {
        // Em 360dp (5 abas = 72dp, área útil ~70dp), Estatísticas com 0.5sp passa de 70dp,
        // mas cabe integralmente em 12sp ao ajustar letterSpacing.
        val resolved = resolveNavBarLabelStyle(
            baseStyle = baseStyle,
            labels = labels,
            availableWidthPx = 70,
            measureWidth = { text, style -> simulatedWidthPx(text, style) },
        )
        assertEquals(12.sp, resolved.fontSize)
        assertEquals(0.1.sp, resolved.letterSpacing)
    }

    @Test
    fun stepsDownGraduallyOnNarrowWidthOrLargerFontScaleWithoutFallingBelowFloor() {
        val mediumScale = resolveNavBarLabelStyle(
            baseStyle = baseStyle,
            labels = labels,
            availableWidthPx = 70,
            measureWidth = { text, style -> simulatedWidthPx(text, style, scale = 1.15f) },
        )
        assertEquals(11.sp, mediumScale.fontSize)
        assertEquals(0.sp, mediumScale.letterSpacing)

        val extremeScale = resolveNavBarLabelStyle(
            baseStyle = baseStyle,
            labels = labels,
            availableWidthPx = 70,
            measureWidth = { text, style -> simulatedWidthPx(text, style, scale = 1.6f) },
        )
        assertEquals(10.sp, extremeScale.fontSize)
        assertEquals(0.sp, extremeScale.letterSpacing)
    }
}
