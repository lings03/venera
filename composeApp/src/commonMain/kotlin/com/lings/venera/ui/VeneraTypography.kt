package com.lings.venera.ui

import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import top.yukonga.miuix.kmp.theme.defaultTextStyles

internal expect fun platformTextStyle(): PlatformTextStyle?

internal fun veneraTextStyles() =
    defaultTextStyles().let { styles ->
        val platform = platformTextStyle()

        fun TextStyle.configured() = copy(platformStyle = platform)
        if (platform == null) {
            styles
        } else {
            styles.copy(
                main = styles.main.configured(),
                paragraph = styles.paragraph.configured(),
                body1 = styles.body1.configured(),
                body2 = styles.body2.configured(),
                button = styles.button.configured(),
                footnote1 = styles.footnote1.configured(),
                footnote2 = styles.footnote2.configured(),
                headline1 = styles.headline1.configured(),
                headline2 = styles.headline2.configured(),
                subtitle = styles.subtitle.configured(),
                title1 = styles.title1.configured(),
                title2 = styles.title2.configured(),
                title3 = styles.title3.configured(),
                title4 = styles.title4.configured(),
            )
        }
    }
