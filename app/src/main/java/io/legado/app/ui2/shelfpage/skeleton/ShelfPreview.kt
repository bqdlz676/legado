package io.legado.app.ui2.shelfpage.skeleton

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import io.legado.app.ui2.shelfpage.state.RawSpineEntry
import io.legado.app.ui2.shelfpage.state.ShelfEmptyReason
import io.legado.app.ui2.shelfpage.state.ShelfSpineProducer
import io.legado.app.ui2.shelfpage.state.ShelfSpineShelf
import io.legado.app.ui2.shelfpage.state.ShelfUiState
import io.legado.app.ui2.shelfpage.view.ShelfScreen
import io.legado.app.ui2.skin.compose.SkinProvider
import io.legado.app.ui2.skin.spec.BuiltinSkins

/**
 * 书架骨架预览：Content 态三套皮肤对照 + Loading / Empty / Error(离线) 三态各一套，共 6 个。
 * 预览事件回调均为空操作；颜色与动效全部走 LocalSkin。
 */
@Preview(showBackground = true, name = "Content·绢帛墨金")
@Composable
private fun PreviewContentSilk() {
    SkinProvider(skin = BuiltinSkins.silkInkGold) {
        ShelfScreen(state = ShelfUiState.fromSpine(sampleShelf()), onEvent = {})
    }
}

@Preview(showBackground = true, name = "Content·青瓷夜雨")
@Composable
private fun PreviewContentCeladon() {
    SkinProvider(skin = BuiltinSkins.celadonNightRain) {
        ShelfScreen(state = ShelfUiState.fromSpine(sampleShelf()), onEvent = {})
    }
}

@Preview(showBackground = true, name = "Content·宣纸素白")
@Composable
private fun PreviewContentRice() {
    SkinProvider(skin = BuiltinSkins.ricePaperPure) {
        ShelfScreen(state = ShelfUiState.fromSpine(sampleShelf()), onEvent = {})
    }
}

@Preview(showBackground = true, name = "Loading·绢帛墨金")
@Composable
private fun PreviewLoading() {
    SkinProvider(skin = BuiltinSkins.silkInkGold) {
        ShelfScreen(state = ShelfUiState.Loading(progress = 0.42f, step = "整理书架"), onEvent = {})
    }
}

@Preview(showBackground = true, name = "Empty·从未导入")
@Composable
private fun PreviewEmpty() {
    SkinProvider(skin = BuiltinSkins.silkInkGold) {
        ShelfScreen(
            state = ShelfUiState.Empty(
                reason = ShelfEmptyReason.ImportNever,
                hint = "书架还空着，先从书源导入一批书吧。",
                actionLabel = "去导入",
            ),
            onEvent = {},
        )
    }
}

@Preview(showBackground = true, name = "Error·离线")
@Composable
private fun PreviewErrorOffline() {
    SkinProvider(skin = BuiltinSkins.silkInkGold) {
        ShelfScreen(
            state = ShelfUiState.Error(reason = "网络连接已断开", retryable = true, offline = true),
            onEvent = {},
        )
    }
}

/** 预览样例：原始条目经生产者校验准入后落快照，走与生产路径同一的四段链。 */
private fun sampleShelf(): ShelfSpineShelf = ShelfSpineProducer.produce(
    listOf(
        RawSpineEntry(id = "b1", title = "诗经", author = "佚名", coverSeed = 11L, progress = 0.62f, unread = 3, spineWidthDp = 28f),
        RawSpineEntry(id = "b2", title = "楚辞", author = "屈原", coverSeed = 22L, progress = 0.18f, unread = 1, spineWidthDp = 30f),
        RawSpineEntry(id = "b3", title = "古文观止", author = "吴楚材", coverSeed = 33L, progress = 1f, unread = 0, spineWidthDp = 26f),
        RawSpineEntry(id = "b4", title = "史记", author = "司马迁", coverSeed = 44L, progress = 0.4f, unread = 0, spineWidthDp = 32f),
    ),
)
