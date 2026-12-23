package io.legado.app.ui2.sourcepage.skeleton

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import io.legado.app.ui2.skin.compose.LocalSkin

/** 空态成因三类：还没导入 / 全部停用 / 搜索无结果。 */
enum class SourceEmptyReason { NeverImported, AllDisabled, NoMatch }

/**
 * 空因串 → [SourceEmptyReason] 纯映射：含「停用」归全部停用，含「搜索」归搜索无结果，
 * 其余归还没导入。匹配失败不抛异常，兜底到 [SourceEmptyReason.NeverImported]。
 */
fun mapEmptyReason(reason: String): SourceEmptyReason {
    val r = reason.trim()
    return when {
        r.contains("停用") -> SourceEmptyReason.AllDisabled
        r.contains("搜索") -> SourceEmptyReason.NoMatch
        else -> SourceEmptyReason.NeverImported
    }
}

/** 空态主文案：三档分别对应「还没导入书源 / 全部书源已停用 / 搜索结果为空」。 */
fun emptyHeadline(kind: SourceEmptyReason): String = when (kind) {
    SourceEmptyReason.NeverImported -> "还没导入书源"
    SourceEmptyReason.AllDisabled -> "全部书源已停用"
    SourceEmptyReason.NoMatch -> "搜索结果为空"
}

/** 空态引导文案：说明下一步可做什么，不重复主文案。 */
fun emptyHint(kind: SourceEmptyReason): String = when (kind) {
    SourceEmptyReason.NeverImported -> "从本地规则文件或链接导入书源，导入后即可在此管理。"
    SourceEmptyReason.AllDisabled -> "没有启用中的书源，可在列表里重新打开开关，或导入新源。"
    SourceEmptyReason.NoMatch -> "换个书名或域名关键词再试，也可清空筛选条件查看全部。"
}

/**
 * 空态渲染：在 [io.legado.app.ui2.sourcepage.state.SourceUiState.Empty] 态挂载。
 *
 * - [reason] 经 [mapEmptyReason] 归类，主文案 / 引导文案取 [emptyHeadline] / [emptyHint]；
 * - 必须有可点重试：点「重试 / 导入」触发 [onRetry]，由上层打开导入流程或刷新；
 * - 屏上始终有图标 + 两行文案 + 操作键，不留空白态。
 */
@Composable
fun SourceEmpty(reason: String, onRetry: () -> Unit) {
    val spec = LocalSkin.current
    val kind = mapEmptyReason(reason)

    Box(
        Modifier
            .background(Color(spec.palette.paperBase))
            .padding(32.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Box(
                Modifier
                    .size(56.dp)
                    .background(Color(spec.palette.paperRaised), CircleShape)
                    .border(1.dp, Color(spec.palette.gold1), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                BasicText("源", style = TextStyle(color = Color(spec.palette.textSecondary)))
            }
            BasicText(
                text = emptyHeadline(kind),
                style = TextStyle(color = Color(spec.palette.textPrimary)),
            )
            BasicText(
                text = emptyHint(kind),
                style = TextStyle(color = Color(spec.palette.textTertiary)),
            )
            RetryButton(onRetry = onRetry)
        }
    }
}

/** 操作键：浮起纸面 + 描金细边；文案随空因切换，点击回调上层。 */
@Composable
private fun RetryButton(onRetry: () -> Unit) {
    val spec = LocalSkin.current
    Box(
        Modifier
            .background(Color(spec.palette.paperRaised), CircleShape)
            .border(1.dp, Color(spec.palette.gold1), CircleShape)
            .clickable(onClick = onRetry)
            .padding(horizontal = 20.dp, vertical = 10.dp),
    ) {
        BasicText(
            text = "重试",
            style = TextStyle(color = Color(spec.palette.textPrimary)),
        )
    }
}
