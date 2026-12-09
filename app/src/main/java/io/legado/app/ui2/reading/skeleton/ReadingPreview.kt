package io.legado.app.ui2.reading.skeleton

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import io.legado.app.ui2.reading.state.ReadingUiState.Empty
import io.legado.app.ui2.reading.state.EmptyReason
import io.legado.app.ui2.reading.state.ReadingUiState.Error
import io.legado.app.ui2.reading.state.ReadingUiState
import io.legado.app.ui2.reading.state.emptyHint
import io.legado.app.ui2.reading.view.ReadingScreen
import io.legado.app.ui2.skin.compose.SkinProvider
import io.legado.app.ui2.skin.spec.BuiltinSkins

/** 预览样例段落：四态与三套皮肤共用，避免每处重复凑文。 */
private val sampleParagraphs = listOf(
    "此开卷第一回也。作者自云：因曾历过一番梦幻之后，故将真事隐去，而借通灵之说，撰此《石头记》一书也。",
    "自又云：今风尘碌碌，一事无成，忽念及当日所有之女子，一一细考较去，觉其行止见识，皆出于我之上。",
    "何我堂堂须眉，诚不若彼裙钗哉？实愧则有余，悔又无益之大无可如何之日也。",
)

private val sampleContent = ReadingUiState.Content(
    bookTitle = "红楼梦",
    chapterTitle = "第一回 甄士隐梦幻识通灵",
    paragraphs = sampleParagraphs,
    progress = 0.32f,
)

/** 四态预览：加载中 / 正文 / 空态 / 错误态，默认绢帛墨金。 */
@Preview(showBackground = true, name = "四态·加载中")
@Composable
private fun LoadingPreview() {
    SkinProvider(skin = BuiltinSkins.silkInkGold) {
        ReadingScreen(state = ReadingUiState.Loading(0.4f), onEvent = {})
    }
}

@Preview(showBackground = true, name = "四态·正文")
@Composable
private fun ContentPreview() {
    SkinProvider(skin = BuiltinSkins.silkInkGold) {
        ReadingScreen(state = sampleContent, onEvent = {})
    }
}

@Preview(showBackground = true, name = "四态·空态")
@Composable
private fun EmptyPreview() {
    SkinProvider(skin = BuiltinSkins.silkInkGold) {
        ReadingScreen(
            state = Empty(
                reason = EmptyReason.NoContent,
                hint = emptyHint(EmptyReason.NoContent),
                actionLabel = "换一章看看",
            ),
            onEvent = {},
        )
    }
}

@Preview(showBackground = true, name = "四态·错误态")
@Composable
private fun ErrorPreview() {
    SkinProvider(skin = BuiltinSkins.silkInkGold) {
        ReadingScreen(
            state = Error(reason = "目录载入失败，请检查网络后重试。", retryable = true),
            onEvent = {},
        )
    }
}

/** 三套皮肤正文对照：青瓷夜雨（暗）/ 宣纸素白（亮）。 */
@Preview(showBackground = true, name = "皮肤·青瓷夜雨")
@Composable
private fun CeladonContentPreview() {
    SkinProvider(skin = BuiltinSkins.celadonNightRain) {
        ReadingScreen(state = sampleContent, onEvent = {})
    }
}

@Preview(showBackground = true, name = "皮肤·宣纸素白")
@Composable
private fun RicePaperContentPreview() {
    SkinProvider(skin = BuiltinSkins.ricePaperPure) {
        ReadingScreen(state = sampleContent, onEvent = {})
    }
}
