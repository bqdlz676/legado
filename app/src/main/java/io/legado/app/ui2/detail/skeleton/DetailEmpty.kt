package io.legado.app.ui2.detail.skeleton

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

/** 空态成因三类：书已被删 / 字段缺失 / 尚未同步；文案映射全分支，不留默认空串。 */
enum class EmptyKind { Deleted, MissingData, NotSynced }

/**
 * 空因串 → [EmptyKind] 纯映射：含「删除」归已删除，含「同步」归未同步，其余归数据缺失。
 * 匹配失败不抛异常，兜底到 [EmptyKind.MissingData]，保证屏上总有兜底文案。
 */
fun mapEmptyKind(reason: String): EmptyKind {
    val r = reason.trim()
    return when {
        r.contains("删除") -> EmptyKind.Deleted
        r.contains("同步") -> EmptyKind.NotSynced
        else -> EmptyKind.MissingData
    }
}

/** 空态主文案：三态分别对应「书籍已删除 / 数据缺失 / 尚未同步」。 */
fun emptyHeadline(kind: EmptyKind): String = when (kind) {
    EmptyKind.Deleted -> "书籍已删除"
    EmptyKind.MissingData -> "数据缺失"
    EmptyKind.NotSynced -> "尚未同步"
}

/** 空态引导文案：说明下一步可做什么，不重复主文案。 */
fun emptyHint(kind: EmptyKind): String = when (kind) {
    EmptyKind.Deleted -> "该书已从书架或源站移除，可刷新重试，或另选一本阅读。"
    EmptyKind.MissingData -> "详情字段尚未回灌，点重试重新拉取书目信息。"
    EmptyKind.NotSynced -> "本地与云端书目尚未同步完成，点重试继续等待同步结果。"
}

/**
 * 空态渲染：在 [io.legado.app.ui2.detail.state.DetailUiState.Empty] 态挂载。
 *
 * - [reason] 经 [mapEmptyKind] 归类，主文案 / 引导文案取 [emptyHeadline] / [emptyHint]；
 * - 必须有可点重试：点「重试」触发 [onRetry]，由上层重新拉取或回到同步流程；
 * - 屏上始终有图标 + 两行文案 + 重试键，不留空白态。
 */
@Composable
fun DetailEmpty(reason: String, onRetry: () -> Unit) {
    val spec = LocalSkin.current
    val kind = mapEmptyKind(reason)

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
                    .border(1.dp, Color(spec.palette.strokeStrong), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                BasicText("空", style = TextStyle(color = Color(spec.palette.textSecondary)))
            }
            BasicText(
                text = emptyHeadline(kind),
                style = TextStyle(color = Color(spec.palette.textPrimary)),
            )
            BasicText(
                text = emptyHint(kind),
                style = TextStyle(color = Color(spec.palette.textTertiary)),
            )
            RetryButton(onRetry)
        }
    }
}

/** 重试键：浮起纸面 + 描金细边；点击回调 [onRetry]。 */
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
