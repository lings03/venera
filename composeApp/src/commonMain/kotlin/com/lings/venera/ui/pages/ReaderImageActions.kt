package com.lings.venera.ui.pages

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.lings.venera.generated.resources.Res
import com.lings.venera.generated.resources.cancel
import com.lings.venera.generated.resources.copy_image
import com.lings.venera.generated.resources.reader_image_choose
import com.lings.venera.generated.resources.reader_image_page
import com.lings.venera.generated.resources.save_image
import com.lings.venera.generated.resources.share
import com.lings.venera.ui.components.AppDialog
import com.lings.venera.ui.components.AppImage
import org.jetbrains.compose.resources.stringResource
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Text

internal enum class ReaderImageAction { Save, SaveAs, Copy, Share }

internal fun readerImageActionPages(visiblePages: List<Int>, currentPage: Int, pageCount: Int): List<Int> =
    visiblePages.filter { it in 0 until pageCount }.distinct().sorted().ifEmpty {
        listOfNotNull(currentPage.takeIf { it in 0 until pageCount })
    }

@Composable
internal fun ReaderImageActionDialog(
    action: ReaderImageAction,
    candidates: List<Int>,
    pages: List<String>,
    sourceKey: String?,
    comicId: String?,
    chapterId: String?,
    onDismiss: () -> Unit,
    onSelected: (Int) -> Unit,
) {
    AppDialog(
        show = true,
        title =
            stringResource(
                when (action) {
                    ReaderImageAction.Save, ReaderImageAction.SaveAs -> Res.string.save_image
                    ReaderImageAction.Copy -> Res.string.copy_image
                    ReaderImageAction.Share -> Res.string.share
                },
            ),
        summary = stringResource(Res.string.reader_image_choose),
        dismissText = stringResource(Res.string.cancel),
        scrollable = false,
        onDismissRequest = onDismiss,
    ) {
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            candidates.forEach { page ->
                val label = stringResource(Res.string.reader_image_page, page + 1)
                Card(
                    modifier = Modifier.width(144.dp).semantics { role = Role.Button },
                    onClick = { onSelected(page) },
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        AppImage(
                            model = pages[page],
                            contentDescription = label,
                            modifier = Modifier.width(144.dp).height(192.dp),
                            contentScale = ContentScale.Fit,
                            sourceKey = sourceKey,
                            comicId = comicId,
                            chapterId = chapterId,
                            page = page + 1,
                        )
                        Text(label, modifier = Modifier.padding(8.dp))
                    }
                }
            }
        }
    }
}
