package com.loggym.ui.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.loggym.R
import com.loggym.ui.theme.LocalLogGymDarkTheme

internal val LocalRootNavigationLock = staticCompositionLocalOf<MutableState<Boolean>?> { null }

/** Estado pertence à entrada de navegação, inclusive durante a transição de saída. */
@Composable
fun RootNavigationLock(locked: Boolean) {
    val owner = LocalRootNavigationLock.current
    SideEffect { owner?.value = locked }
    DisposableEffect(owner) { onDispose { owner?.value = false } }
}

@Composable
internal fun RootNavigationBar(selected: TopLevelDestination, enabled: Boolean, onSelect: (TopLevelDestination) -> Unit) {
    val dark = LocalLogGymDarkTheme.current
    // Altura flexível: não cortar rótulos quando a fonte do sistema cresce.
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, tonalElevation = 3.dp) {
        Row(Modifier.fillMaxWidth().navigationBarsPadding().selectableGroup().testTag("root-navigation")) {
            TopLevelDestination.entries.forEach { destination ->
                val current = selected == destination
                val description = stringResource(if (destination == TopLevelDestination.SETTINGS) R.string.settings_title else destination.label)
                val interactionSource = remember(destination) { MutableInteractionSource() }
                val isPressed by interactionSource.collectIsPressedAsState()
                val isFocused by interactionSource.collectIsFocusedAsState()
                val pillColor = when {
                    isPressed -> MaterialTheme.colorScheme.primary.copy(alpha = if (dark) 0.28f else 0.24f)
                    isFocused -> MaterialTheme.colorScheme.primary.copy(alpha = if (dark) 0.22f else 0.18f)
                    current -> MaterialTheme.colorScheme.primary.copy(alpha = if (dark) 0.20f else 0.14f)
                    else -> Color.Transparent
                }
                val iconTint = if (current || isPressed) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
                Column(
                    Modifier
                        .weight(1f)
                        .heightIn(min = 72.dp)
                        .selectable(
                            selected = current,
                            interactionSource = interactionSource,
                            indication = null,
                            enabled = enabled,
                            role = Role.Tab,
                            onClick = { onSelect(destination) },
                        )
                        .testTag("tab-${destination.name.lowercase()}")
                        .semantics { contentDescription = description }
                        .padding(vertical = 8.dp, horizontal = 2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Box(
                        Modifier
                            .width(56.dp)
                            .height(32.dp)
                            .clip(CircleShape)
                            .background(pillColor)
                            .indication(interactionSource, ripple(bounded = true, color = MaterialTheme.colorScheme.primary))
                            .testTag("tab-indicator-${destination.name.lowercase()}"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            painterResource(destination.icon),
                            contentDescription = null,
                            modifier = Modifier.size(24.dp),
                            tint = iconTint,
                        )
                    }
                    Text(
                        stringResource(destination.label),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (current) FontWeight.SemiBold else FontWeight.Medium,
                        textAlign = TextAlign.Center,
                        color = if (current) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
