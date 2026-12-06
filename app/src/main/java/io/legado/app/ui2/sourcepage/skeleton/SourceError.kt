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

/** 失败成因三类：规则解析失败 / 网络超时 / 权限不足。 */
enum class SourceErrorKind { RuleParse, Timeout, Permission }

/**
 * 失败消息串 → [SourceErrorKind] 纯映射：
 * 含「权限」归权限不足；含「超时 / 网络 / 连接」归网络超时；其余（含解析 / 规则）归规则解析失败。
 * 未知措辞兜底到 [SourceErrorKind.RuleParse]，不抛异常。
 */
fun mapErrorKind(msg: String): SourceErrorKind {
    val m = msg.trim()
    return when {
        m.contains("权限") -> SourceErrorKind.Permission
        m.contains("超时") || m.contains("网络") || m.contains("连接") -> SourceErrorKind.Timeout
        else -> SourceErrorKind.RuleParse
    }
}

/** 失败主文案：三档分别对应「规则解析失败 / 网络超时 / 权限不足」。 */
fun errorHeadline(kind: SourceErrorKind): String = when (kind) {
    SourceErrorKind.RuleParse -> "规则解析失败"
    SourceErrorKind.Timeout -> "网络超时"
    SourceErrorKind.Permission -> "权限不足"
}

/** 失败引导文案：按成因给下一步出口，不重复主文案。 */
fun errorHint(kind: SourceErrorKind): String = when (kind) {
    SourceErrorKind.RuleParse -> "书源规则格式异常，可重试；若持续失败请更换书源。"
    SourceErrorKind.Timeout -> "连接书源站点超时，可检查网络后再次重试。"
    SourceErrorKind.Permission -> "缺少读取规则文件或联网权限，请到系统设置授予后重试。"
}

/** 重试是否可用：三类失败都允许重试，门控恒 true，留位给后续按成因收紧。 */
fun retryEnabled(kind: SourceErrorKind): Boolean = true

/**
 * 错误态渲染：在 [io.legado.app.ui2.sourcepage.state.SourceUiState.Failed] 态挂载。
 *
 * - [msg] 经 [mapErrorKind] 归类，主文案 / 引导文案取 [errorHeadline] / [errorHint]；
 * - 主「重试」键点击触发 [onRetry]；三类失败均给重试出口，不藏崩溃细节。
 */
@Composable
fun SourceError(msg: String, onRetry: () -> Unit) {
    val spec = LocalSkin.current
    val kind = mapErrorKind(msg)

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
                    .border(1.dp, Color(spec.palette.warn), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                BasicText("!", style = TextStyle(color = Color(spec.palette.warn)))
            }
            BasicText(
                text = errorHeadline(kind),
                style = TextStyle(color = Color(spec.palette.textPrimary)),
            )
            BasicText(
                text = errorHint(kind),
                style = TextStyle(color = Color(spec.palette.textTertiary)),
            )
            if (retryEnabled(kind)) {
                RetryButton(onRetry = onRetry)
            }
        }
    }
}

/** 重试键：浮起纸面 + 描金细边；点击回调上层重新载入。 */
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
