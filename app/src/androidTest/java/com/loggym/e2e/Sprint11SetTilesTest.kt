package com.loggym.e2e

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.loggym.domain.model.*
import com.loggym.ui.session.SetEntry
import com.loggym.ui.session.SetTilesRow
import com.loggym.ui.theme.LogGymTheme
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import java.time.Duration

/** S11: blocos de série com alvos de 48 dp, estados acessíveis e ações separadas. */
@RunWith(AndroidJUnit4::class)
class Sprint11SetTilesTest {
    @get:Rule val compose = createComposeRule()

    @Test fun tilesExposeSeparateActionsStatesAndTargetsAtLargeFont() {
        val scale = mutableStateOf(1f)
        val events = mutableListOf<String>()
        val sets = listOf(SessionSet(11, 0, 22.5, 8, true), SessionSet(12, 1, 22.5, null, false), SessionSet(13, 2, null, null, false))
        val exercise = SessionExercise(1, 2, "Supino", emptySet(), 0,
            ExerciseTarget.Repetitions(3, 8, 12, Duration.ofSeconds(37)), sets)
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, scale.value)) {
                LogGymTheme {
                    Column(Modifier.width(320.dp)) {
                        SetTilesRow(exercise, sets.associate { it.id to SetEntry.from(it) }, busy = false, completing = emptySet(),
                            onPrimary = { events += "primary-${it.id}" }, onEdit = { events += "edit-${it.id}" },
                            onRemove = { events += "remove-${it.id}" }, onAdd = { events += "add" })
                    }
                }
            }
        }
        for (factor in listOf(1f, 2f)) {
            compose.runOnIdle { scale.value = factor }
            compose.onNodeWithContentDescription("Concluir série 2 de Supino")
                .assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp).assertIsNotSelected()
            compose.onAllNodesWithContentDescription("Editar série 1 de Supino").onFirst().assertIsSelected()
            compose.onNodeWithContentDescription("Adicionar série").assertHeightIsAtLeast(48.dp)
        }
        compose.onNodeWithContentDescription("Concluir série 2 de Supino").performClick()
        compose.onAllNodesWithContentDescription("Editar série 2 de Supino").onLast().performClick()
        compose.onNodeWithContentDescription("Adicionar série").performClick()
        val remove = compose.onNodeWithTag("set-row-13").fetchSemanticsNode().config[SemanticsActions.CustomActions]
            .first { it.label == "Remover série 3" }
        compose.runOnIdle { remove.action() }
        compose.onNodeWithText("8/8–12", substring = false).assertExists()
        compose.onAllNodesWithText("22,5 kg").assertCountEquals(2)
        compose.runOnIdle { assertEquals(listOf("primary-12", "edit-12", "add", "remove-13"), events) }
    }

    @Test fun longPressOnPrimaryTileOpensEditorWithoutFiringPrimaryInLightAndDark() {
        val dark = mutableStateOf(false)
        val events = mutableListOf<String>()
        val sets = listOf(SessionSet(12, 0, 24.0, 10, false))
        val exercise = SessionExercise(1, 2, "Supino", emptySet(), 0,
            ExerciseTarget.Repetitions(1, 8, 12, Duration.ofSeconds(60)), sets)
        compose.setContent {
            LogGymTheme(darkTheme = dark.value) {
                Column(Modifier.width(320.dp)) {
                    SetTilesRow(exercise, sets.associate { it.id to SetEntry.from(it) }, busy = false, completing = emptySet(),
                        onPrimary = { events += "primary-${it.id}" }, onEdit = { events += "edit-${it.id}" },
                        onRemove = { events += "remove-${it.id}" }, onAdd = { events += "add" })
                }
            }
        }
        for (isDark in listOf(false, true)) {
            compose.runOnIdle {
                dark.value = isDark
                events.clear()
            }
            compose.onNodeWithTag("set-12-primary").performTouchInput { longClick() }
            compose.runOnIdle { assertEquals(listOf("edit-12"), events) }

            compose.onNodeWithTag("set-12-primary").performClick()
            compose.runOnIdle { assertEquals(listOf("edit-12", "primary-12"), events) }

            compose.onNodeWithTag("set-12-edit").performClick()
            compose.runOnIdle { assertEquals(listOf("edit-12", "primary-12", "edit-12"), events) }
        }
    }
}
