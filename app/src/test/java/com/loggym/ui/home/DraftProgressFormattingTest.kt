package com.loggym.ui.home

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import androidx.test.core.app.ApplicationProvider
import com.loggym.ui.util.DraftStartDisplay
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.util.Locale

/**
 * Garante a concordância gramatical real (singular/plural) do resumo de progresso do rascunho na Home
 * nos três formatos de início (hoje, ontem e data explícita), inclusive sob locale pt-BR onde o CLDR
 * mapeia quantidade 0 para `one`.
 */
@RunWith(RobolectricTestRunner::class)
class DraftProgressFormattingTest {

    private fun resourcesFor(locale: Locale): Resources {
        val base = ApplicationProvider.getApplicationContext<Context>()
        val config = Configuration(base.resources.configuration).apply { setLocale(locale) }
        return base.createConfigurationContext(config).resources
    }

    private val locales = listOf(Locale.forLanguageTag("pt-BR"), Locale.US)

    @Test
    fun singleTotalSetUsesSingularInAllDateVariants() {
        for (locale in locales) {
            val res = resourcesFor(locale)
            assertEquals(
                "Iniciado às 18:30 · 1/1 série",
                formatDraftProgress(res, DraftStartDisplay.Today("18:30"), done = 1, total = 1),
            )
            assertEquals(
                "Iniciado ontem às 23:55 · 0/1 série",
                formatDraftProgress(res, DraftStartDisplay.Yesterday("23:55"), done = 0, total = 1),
            )
            assertEquals(
                "Iniciado em 05/12 às 07:15 · 1/1 série",
                formatDraftProgress(res, DraftStartDisplay.OnDate("05/12", "07:15"), done = 1, total = 1),
            )
        }
    }

    @Test
    fun multipleTotalSetsUsePluralInAllDateVariants() {
        for (locale in locales) {
            val res = resourcesFor(locale)
            assertEquals(
                "Iniciado às 18:30 · 1/2 séries",
                formatDraftProgress(res, DraftStartDisplay.Today("18:30"), done = 1, total = 2),
            )
            assertEquals(
                "Iniciado ontem às 23:55 · 2/2 séries",
                formatDraftProgress(res, DraftStartDisplay.Yesterday("23:55"), done = 2, total = 2),
            )
            assertEquals(
                "Iniciado em 30/12/2025 às 19:45 · 0/2 séries",
                formatDraftProgress(res, DraftStartDisplay.OnDate("30/12/2025", "19:45"), done = 0, total = 2),
            )
        }
    }

    @Test
    fun zeroTotalSetsUsesPluralConsistentlyAcrossPtBrAndEnUsLocales() {
        for (locale in locales) {
            val res = resourcesFor(locale)
            assertEquals(
                "Iniciado às 18:30 · 0/0 séries",
                formatDraftProgress(res, DraftStartDisplay.Today("18:30"), done = 0, total = 0),
            )
            assertEquals(
                "Iniciado ontem às 23:55 · 0/0 séries",
                formatDraftProgress(res, DraftStartDisplay.Yesterday("23:55"), done = 0, total = 0),
            )
            assertEquals(
                "Iniciado em 05/12 às 07:15 · 0/0 séries",
                formatDraftProgress(res, DraftStartDisplay.OnDate("05/12", "07:15"), done = 0, total = 0),
            )
        }
    }
}
