package io.legado.app.ui2.shelfpage.view

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import io.legado.app.ui2.shelfpage.state.ShelfEvent
import io.legado.app.ui2.shelfpage.state.ShelfUiState
import io.legado.app.ui2.shelfpage.skeleton.ShelfEmptyIllustration
import io.legado.app.ui2.shelfpage.skeleton.ShelfOfflineNotice
import io.legado.app.ui2.shelfpage.skeleton.ShelfSkeleton
import io.legado.app.ui2.skin.compose.LocalSkin

/**
 * 非内容态统一渲染：Loading 骨架 / Empty 引导 / Error 横幅。
 * Content 由 [ShelfScreen] 的书脊列表负责，本件收到 Content 时不落任何占位。
 * 三态都有可见内容；Empty 必给下一步动作，Error 断网走专门横幅。
 */
@Composable
fun ShelfStates(
    state: ShelfUiState,
    onEvent: (ShelfEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    when (state) {
        is ShelfUiState.Loading -> ShelfSkeleton(modifier)
        is ShelfUiState.Empty -> EmptyBody(state, onEvent, modifier)
        is ShelfUiState.Error -> ErrorBody(state, onEvent, modifier)
        is ShelfUiState.Content -> Unit
    }
}

@Composable
private fun EmptyBody(
    state: ShelfUiState.Empty,
    onEvent: (ShelfEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val spec = LocalSkin.current
    Column(
        modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        ShelfEmptyIllustration(reason = state.reason)
        Spacer(Modifier.height(16.dp))
        BasicText(
            text = state.hint,
            style = TextStyle(color = Color(spec.palette.textSecondary)),
        )
        if (state.hasAction) {
            Spacer(Modifier.height(12.dp))
            ActionButton(label = state.actionLabel.orEmpty(), onClick = { onEvent(ShelfEvent.Import) })
        }
    }
}

@Composable
private fun ErrorBody(
    state: ShelfUiState.Error,
    onEvent: (ShelfEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (state.offline) {
        ShelfOfflineNotice(onRetry = { onEvent(ShelfEvent.Retry) }, modifier = modifier)
        return
    }
    val spec = LocalSkin.current
    Column(
        modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        BasicText(
            text = state.reason,
            style = TextStyle(color = Color(spec.palette.textPrimary)),
        )
        if (state.retryable) {
            Spacer(Modifier.height(12.dp))
            ActionButton(label = "重试", onClick = { onEvent(ShelfEvent.Retry) })
        }
    }
}

/** 通用描金按钮：底色 accent，文字 textPrimary；不引按钮库。 */
@Composable
private fun ActionButton(label: String, onClick: () -> Unit) {
    val spec = LocalSkin.current
    Box(
        Modifier
            .background(Color(spec.palette.accent))
            .padding(horizontal = 18.dp, vertical = 10.dp)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = label,
            style = TextStyle(color = Color(spec.palette.textPrimary)),
        )
    }
}
