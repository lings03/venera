package com.lings.venera.ui

import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.HoverInteraction
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import kotlinx.coroutines.flow.filterNot

/** Keep the theme's press and keyboard-focus feedback without tinting rows on mouse hover. */
@Composable
internal fun rememberVeneraIndication() =
    LocalIndication.current.let { indication ->
        remember(indication) {
            if (indication is IndicationNodeFactory) HoverFreeIndication(indication) else indication
        }
    }

internal data class HoverFreeIndication(
    private val delegate: IndicationNodeFactory,
) : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource) =
        delegate.create(
            object : InteractionSource {
                override val interactions = interactionSource.interactions.filterNot { it is HoverInteraction }
            },
        )
}
