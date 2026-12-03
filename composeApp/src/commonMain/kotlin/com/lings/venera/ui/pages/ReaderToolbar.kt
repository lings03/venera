package com.lings.venera.ui.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

internal data class ReaderToolbarAction(
    val key: String,
    val icon: ImageVector,
    val label: String,
    val description: String = label,
    val selected: Boolean = false,
    val enabled: Boolean = true,
    val onClick: () -> Unit,
    val onLongPress: (() -> Unit)? = null,
    val longPressLabel: String? = null,
)

/** Flat, directly accessible actions with enough space for translated and scaled labels. */
@Composable
internal fun ReaderToolbar(actions: List<ReaderToolbarAction>) {
    if (actions.isEmpty()) return
    val labelStyle = MiuixTheme.textStyles.footnote1.copy(fontSize = 11.sp, lineHeight = 14.sp)
    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val cellWidth =
        with(density) {
            val labelWidth =
                actions.maxOf { textMeasurer.measure(it.label, labelStyle, softWrap = false).size.width }.toDp()
            (labelWidth + 4.dp).coerceIn(48.dp, 112.dp)
        }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val capacity = (maxWidth / cellWidth).toInt().coerceIn(1, actions.size)
        val rowCount = (actions.size + capacity - 1) / capacity
        val columns = (actions.size + rowCount - 1) / rowCount
        Column {
            actions.chunked(columns).forEach { row ->
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                    row.forEach { action ->
                        key(action.key) {
                            val color =
                                when {
                                    !action.enabled -> MiuixTheme.colorScheme.disabledOnSecondaryVariant
                                    action.selected -> MiuixTheme.colorScheme.primary
                                    else -> MiuixTheme.colorScheme.onSurfaceContainer
                                }
                            Card(
                                modifier =
                                    Modifier.weight(1F).fillMaxHeight().semantics {
                                        role = Role.Button
                                        selected = action.selected
                                        if (action.description != action.label) contentDescription = action.description
                                        if (!action.enabled) disabled()
                                    },
                                cornerRadius = 10.dp,
                                colors = CardDefaults.defaultColors(color = Color.Transparent, contentColor = color),
                                insideMargin = PaddingValues(0.dp),
                                showIndication = true,
                                onClick = action.onClick.takeIf { action.enabled },
                                onLongPress = action.onLongPress.takeIf { action.enabled },
                            ) {
                                Column(
                                    modifier =
                                        Modifier.fillMaxWidth().heightIn(min = 48.dp).semantics {
                                            if (action.enabled && action.onLongPress != null) {
                                                onLongClick(label = action.longPressLabel, action = null)
                                            }
                                        },
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
                                ) {
                                    Icon(
                                        action.icon,
                                        contentDescription = null,
                                        modifier = Modifier.size(20.dp),
                                        tint = color,
                                    )
                                    Text(action.label, color = color, style = labelStyle, textAlign = TextAlign.Center)
                                }
                            }
                        }
                    }
                    repeat(columns - row.size) { Spacer(Modifier.weight(1F)) }
                }
            }
        }
    }
}
