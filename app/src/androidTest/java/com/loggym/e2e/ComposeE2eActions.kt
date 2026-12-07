package com.loggym.e2e

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.ComposeTestRule

internal fun textOrDescription(text: String): SemanticsMatcher =
    hasText(text) or hasContentDescription(text)

/** Rola todos os contêineres roláveis tentando tornar o alvo correspondente visível. */
internal fun ComposeTestRule.scrollToNode(text: String) {
    val matcher = textOrDescription(text)
    val scrollables = onAllNodes(hasScrollAction())
    repeat(scrollables.fetchSemanticsNodes().size) { index ->
        runCatching { scrollables[index].performScrollToNode(matcher) }
    }
}

/** Aguarda o elemento aparecer, rolando listas quando ele está fora da área visível. */
internal fun ComposeTestRule.waitForNode(text: String, timeoutMillis: Long = 15_000) {
    val matcher = textOrDescription(text)
    try {
        waitUntil(timeoutMillis) {
            onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() || run {
                scrollToNode(text)
                onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty()
            }
        }
    } catch (error: ComposeTimeoutException) {
        val roots = onAllNodes(isRoot())
        val tree = roots.fetchSemanticsNodes().indices.joinToString("\n") { roots[it].printToString() }
        throw AssertionError("Não encontrado: $text\n$tree", error)
    }
}

/** Aguarda o elemento clicável (excluindo campos de texto), rola até ele e realiza o toque. */
internal fun ComposeTestRule.clickNode(text: String, timeoutMillis: Long = 15_000) {
    waitForNode(text, timeoutMillis)
    val target = textOrDescription(text) and !hasSetTextAction() and hasClickAction() and isEnabled()
    waitUntil(timeoutMillis) { onAllNodes(target).fetchSemanticsNodes().isNotEmpty() }
    val node = onAllNodes(target).onFirst()
    runCatching { node.performScrollTo() }
    node.assertIsDisplayed().performClick()
    waitForIdle()
}

/** Abre a folha de edição da série a partir do bloco na tela de execução (S11+). */
internal fun ComposeTestRule.openSetTile(index: Int, exercise: String) {
    val label = "Editar série $index de $exercise"
    val target = hasContentDescription(label) and hasClickAction()
    waitUntil(15_000) {
        onAllNodes(target).fetchSemanticsNodes().isNotEmpty() || run {
            scrollToNode(label)
            onAllNodes(target).fetchSemanticsNodes().isNotEmpty()
        }
    }
    runCatching {
        onAllNodes(hasScrollAction()).onFirst().performScrollToNode(hasContentDescription(label))
    }
    onAllNodes(target).onLast().performScrollTo().performClick()
    waitForIdle()
}

/** Aguarda um campo identificado por contentDescription e insere o valor informado. */
internal fun ComposeTestRule.typeInField(description: String, value: String) {
    waitUntil(5_000) { onAllNodesWithContentDescription(description).fetchSemanticsNodes().isNotEmpty() }
    onNodeWithContentDescription(description).performTextInput(value)
    waitForIdle()
}
