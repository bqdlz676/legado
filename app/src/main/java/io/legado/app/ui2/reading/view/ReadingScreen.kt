package io.legado.app.ui2.reading.view

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import io.legado.app.ui2.reading.skeleton.ReadingProgressBar
import io.legado.app.ui2.reading.skeleton.ReadingSkeleton
import io.legado.app.ui2.reading.state.ReadingEvent
import io.legado.app.ui2.reading.state.ReadingUiState
import io.legado.app.ui2.reading.state.ReadingViewport
import io.legado.app.ui2.skin.compose.LocalSkin

/** 壳层默认版心；真实版心尺寸待布局层回灌约束后替换。 */
private val defaultViewport = ReadingViewport(
    width = 1080,
    height = 1920,
    paddingHorizontal = 48,
    paddingVertical = 64,
    lineSpacing = 1.6f,
)

/**
 * 阅读页顶层：按 [ReadingUiState] 四态分支渲染。
 * - [ReadingUiState.Loading]：骨架灰条；
 * - [ReadingUiState.Content]：分页正文 + 底部进度细线；
 * - [ReadingUiState.Empty] / [ReadingUiState.Error]：统一空错视图。
 * 点按中央切换工具栏显隐；取色一律走 `LocalSkin.current.palette`，不硬编码。
 */
@Composable
fun ReadingScreen(
    state: ReadingUiState,
    onEvent: (ReadingEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val spec = LocalSkin.current
    var toolbarVisible by remember { mutableStateOf(false) }

    Box(
        modifier
            .fillMaxSize()
            .background(Color(spec.palette.paperBase)),
    ) {
        when (state) {
            is ReadingUiState.Loading -> ReadingSkeleton(Modifier.fillMaxSize())
            is ReadingUiState.Content -> ReadingPager(
                paragraphs = state.paragraphs,
                viewport = defaultViewport,
                modifier = Modifier.fillMaxSize(),
            )
            is ReadingUiState.Empty,
            is ReadingUiState.Error -> ReadingEmptyError(
                state = state,
                onEvent = onEvent,
                modifier = Modifier.fillMaxSize(),
            )
        }

        if (state is ReadingUiState.Content) {
            ReadingProgressBar(
                progress = state.progress,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth(),
            )
        }

        // 中央点按捕获层：先于工具栏绘制，工具栏浮于其上可优先接收点击。
        Box(
            Modifier
                .matchParentSize()
                .clickable {
                    toolbarVisible = !toolbarVisible
                    onEvent(ReadingEvent.TapCenter)
                },
        )

        ReadingToolbar(
            visible = toolbarVisible,
            chapterTitle = (state as? ReadingUiState.Content)?.chapterTitle.orEmpty(),
            progress = (state as? ReadingUiState.Content)?.progress ?: 0f,
            onEvent = { event ->
                if (event is ReadingEvent.TapCenter) toolbarVisible = !toolbarVisible
                onEvent(event)
            },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth(),
        )
    }
}
