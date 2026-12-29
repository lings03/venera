package com.lings.venera.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicSecureTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.text.input.byValue
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextFieldDefaults
import top.yukonga.miuix.kmp.squircle.squircleBackground
import top.yukonga.miuix.kmp.squircle.squircleBorder
import top.yukonga.miuix.kmp.theme.LocalContentColor
import top.yukonga.miuix.kmp.theme.MiuixTheme

private val pinInput = InputTransformation.byValue { _, proposed -> proposed.filter(Char::isDigit).take(12) }

@Composable
internal fun AppPasswordField(
    state: TextFieldState,
    label: String,
    modifier: Modifier = Modifier,
    isPin: Boolean = false,
    onDone: (() -> Unit)? = null,
) {
    val interactions = remember { MutableInteractionSource() }
    val focused by interactions.collectIsFocusedAsState()
    val colors = TextFieldDefaults.textFieldColors()
    val radius = TextFieldDefaults.CornerRadius
    val margin = TextFieldDefaults.InsideMargin
    BasicSecureTextField(
        state = state,
        modifier = modifier,
        textObfuscationMode = TextObfuscationMode.Hidden,
        inputTransformation = if (isPin) pinInput else null,
        keyboardOptions =
            KeyboardOptions(
                autoCorrectEnabled = false,
                keyboardType = if (isPin) KeyboardType.NumberPassword else KeyboardType.Password,
                imeAction = if (onDone != null) ImeAction.Done else ImeAction.Default,
            ),
        onKeyboardAction = onDone?.let { action -> KeyboardActionHandler { action() } },
        interactionSource = interactions,
        cursorBrush = SolidColor(colors.borderColor),
        textStyle = MiuixTheme.textStyles.main.copy(color = LocalContentColor.current),
        decorator = { innerTextField ->
            val floating by animateFloatAsState(if (state.text.isEmpty()) 0f else 1f)
            val offset = margin.height * (floating / 2)
            Box(
                modifier =
                    Modifier
                        .squircleBackground(color = colors.backgroundColor, cornerRadius = radius)
                        .squircleBorder(
                            width = if (focused) 2.dp else 0.dp,
                            color = colors.borderColor,
                            cornerRadius = radius,
                        ).padding(horizontal = margin.width, vertical = margin.height),
            ) {
                Text(
                    text = label,
                    modifier = Modifier.offset(y = -offset),
                    color = colors.labelColor,
                    fontWeight = FontWeight.Medium,
                    fontSize = (17 - 7 * floating).sp,
                )
                Box(Modifier.offset(y = offset)) { innerTextField() }
            }
        },
    )
}
