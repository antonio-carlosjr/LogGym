package com.loggym.e2e

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.loggym.ui.navigation.RootNavigationBar
import com.loggym.ui.navigation.TopLevelDestination
import com.loggym.ui.theme.LogGymTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RootNavigationBarResponsiveTest {

    @get:Rule
    val compose = createComposeRule()

    private fun assertAllLabelsSingleLineWithoutOverflow(width: Dp, fontScale: Float) {
        compose.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(density = baseDensity.density, fontScale = fontScale),
            ) {
                LogGymTheme(darkTheme = true) {
                    Box(Modifier.width(width)) {
                        RootNavigationBar(
                            selected = TopLevelDestination.STATISTICS,
                            enabled = true,
                            onSelect = {},
                        )
                    }
                }
            }
        }
        compose.waitForIdle()

        TopLevelDestination.entries.forEach { destination ->
            val tag = "tab-label-${destination.name.lowercase()}"
            val node = compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode()
            val results = mutableListOf<TextLayoutResult>()
            val action = node.config[SemanticsActions.GetTextLayoutResult].action
            assertTrue("GetTextLayoutResult ausente em $tag", action?.invoke(results) == true)
            assertTrue("TextLayoutResult vazio em $tag", results.isNotEmpty())
            val layout = results.first()
            assertEquals(
                "Rótulo $tag quebrou linha em width=$width fontScale=$fontScale",
                1,
                layout.lineCount,
            )
            assertFalse(
                "Rótulo $tag sofreu corte visual em width=$width fontScale=$fontScale",
                layout.hasVisualOverflow,
            )
        }
    }

    @Test
    fun galaxyS23WidthDefaultFontRendersEstatisticasInSingleLine() {
        assertAllLabelsSingleLineWithoutOverflow(width = 360.dp, fontScale = 1.0f)
    }

    @Test
    fun galaxyS23WidthScaledFontRendersEstatisticasInSingleLine() {
        assertAllLabelsSingleLineWithoutOverflow(width = 360.dp, fontScale = 1.15f)
    }

    @Test
    fun compactPhoneWidthRendersEstatisticasInSingleLine() {
        assertAllLabelsSingleLineWithoutOverflow(width = 320.dp, fontScale = 1.0f)
    }

    @Test
    fun standardWidePhoneRendersAllLabelsInSingleLine() {
        assertAllLabelsSingleLineWithoutOverflow(width = 412.dp, fontScale = 1.0f)
    }
}
