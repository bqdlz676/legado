package io.legado.app.ui2.detail.skeleton

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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

/** 失败成因两类：断网 / 解析失败；离线缓存入口仅对断网态开放。 */
enum class ErrorKind { Offline, Parse }

/**
 * 失败消息串 → [ErrorKind] 纯映射：含「网 / 断 / 连接 / 离线」归断网，其余归解析失败。
 * 未知措辞兜底到 [ErrorKind.Parse]，不抛异常。
 */
fun mapErrorKind(msg: String): ErrorKind {
    val m = msg.trim()
    return when {
        m.contains("网") || m.contains("断") || m.contains("连接") || m.contains("离线") -> ErrorKind.Offline
        else -> ErrorKind.Parse
    }
}

/** 失败主文案：断网与解析失败两种措辞。 */
fun errorHeadline(kind: ErrorKind): String = when (kind) {
    ErrorKind.Offline -> "网络已断开"
    ErrorKind.Parse -> "内容解析失败"
}

/** 失败引导文案：断网提示可看缓存，解析失败提示换源重试。 */
fun errorHint(kind: ErrorKind): String = when (kind) {
    ErrorKind.Offline -> "当前无可用网络，可重试连接，或先阅读本机已缓存的章节。"
    ErrorKind.Parse -> "书籍元信息格式异常，可重试；若持续失败请尝试更换书源。"
}

/** 离线缓存入口是否可见：仅断网态给「离线看缓存」，解析失败不挂该入口。 */
fun cacheEntryAvailable(kind: ErrorKind): Boolean = kind == ErrorKind.Offline

/** 重试是否可用：两类失败都允许重试，门控恒 true，留位给后续按成因收紧。 */
fun retryEnabled(kind: ErrorKind): Boolean = true

/**
 * 错误态渲染：在 [io.legado.app.ui2.detail.state.DetailUiState.Failed] 态挂载。
 *
 * - [msg] 经 [mapErrorKind] 归类，主文案 / 引导文案取 [errorHeadline] / [errorHint]；
 * - 主「重试」键点击触发 [onRetry]；断网态另给次入口「离线看缓存」，点击触发 [onOpenCache]；
 * - 解析失败态不渲染缓存入口，避免引导用户去看不存在的离线内容。
 */
@Composable
fun DetailError(
    msg: String,
    onRetry: () -> Unit,
    onOpenCache: () -> Unit = onRetry,
) {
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
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                RetryButton(onRetry)
                if (cacheEntryAvailable(kind)) {
                    CacheButton(onOpenCache)
                }
            }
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

/** 离线缓存次入口：纯文字键；点击回调 [onOpenCache]，由上层打开本地缓存章节。 */
@Composable
private fun CacheButton(onOpenCache: () -> Unit) {
    val spec = LocalSkin.current
    Box(
        Modifier
            .clickable(onClick = onOpenCache)
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        BasicText(
            text = "离线看缓存",
            style = TextStyle(color = Color(spec.palette.gold1)),
        )
    }
}
