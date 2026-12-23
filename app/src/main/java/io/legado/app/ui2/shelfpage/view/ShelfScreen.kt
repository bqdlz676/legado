package io.legado.app.ui2.shelfpage.view

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import io.legado.app.ui2.shelfpage.state.ShelfEvent
import io.legado.app.ui2.shelfpage.state.ShelfUiState
import io.legado.app.ui2.skin.compose.LocalSkin

/**
 * 书架页骨架根：顶栏 + 四态分派。Content 走横向滚动书脊列表，
 * Loading / Empty / Error 统一交给 [ShelfStates]。颜色全部取 LocalSkin，无硬编码。
 */
@Composable
fun ShelfScreen(
    state: ShelfUiState,
    onEvent: (ShelfEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val spec = LocalSkin.current
    Column(
        modifier
            .background(Color(spec.palette.paperBase))
            .fillMaxSize(),
    ) {
        ShelfTopBar(
            title = "书架",
            onImport = { onEvent(ShelfEvent.Import) },
            onSort = { /* 排序事件口径后续单接入，触点保留 */ },
        )
        when (state) {
            is ShelfUiState.Content -> ContentRow(state, onEvent)
            else -> ShelfStates(state, onEvent)
        }
    }
}

@Composable
private fun ContentRow(
    state: ShelfUiState.Content,
    onEvent: (ShelfEvent) -> Unit,
) {
    // 空书架：书脊分支整支不出现，不落空 LazyRow 吞槽位；空态引导由宿主推 Empty 态交 ShelfStates。
    if (state.books.isEmpty()) return
    LazyRow(
        contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(state.books) { book ->
            Box(
                Modifier.combinedClickable(
                    onClick = { onEvent(ShelfEvent.Open(book.id)) },
                    onLongClick = { onEvent(ShelfEvent.LongPress(book.id)) },
                ),
            ) {
                ShelfSpine(book = book, onClick = { onEvent(ShelfEvent.Open(book.id)) })
            }
        }
    }
}
