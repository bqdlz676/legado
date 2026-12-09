package io.legado.app.ui.rss.source.debug.ink

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.rss.ink.RssEmptyState
import io.legado.app.ui.rss.ink.RssTopAction
import io.legado.app.ui.rss.ink.RssTopBar
import io.legado.app.ui.rss.ink.rssCardRadius
import io.legado.app.ui.rss.ink.rssCinnabar
import io.legado.app.ui.rss.ink.rssGap
import io.legado.app.ui.rss.ink.rssGold
import io.legado.app.ui.rss.ink.rssInk
import io.legado.app.ui.rss.ink.rssMonoFamily
import io.legado.app.ui.rss.ink.rssPaper
import io.legado.app.ui.rss.ink.rssSecondary
import io.legado.app.ui.rss.ink.rssSerifFamily
import io.legado.app.ui.rss.ink.rssSurface
import io.legado.app.ui.rss.ink.rssTertiary

/**
 * 落文 · 订阅源调试 Compose 新壳。
 *
 * 规则 / 响应日志用等宽字体逐行铺开；顶部搜索触发调试，动作槽可查看列表源 / 正文源原始
 * HTML。调试通道占用、解析执行仍在宿主 [io.legado.app.ui.rss.source.debug.RssSourceDebugModel]，
 * 壳内只承接日志条目与启停态。
 */
@Composable
fun RssSourceDebugShell(
    sourceName: String?,
    logs: List<String>,
    loading: Boolean,
    onStartSearch: (String) -> Unit,
    onShowListSrc: () -> Unit,
    onShowContentSrc: () -> Unit,
    onBack: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    Column(
        modifier = Modifier.fillMaxSize().background(rssPaper),
    ) {
        RssTopBar(
            title = sourceName?.ifBlank { "源调试" } ?: "源调试",
            onBack = onBack,
            actions = listOf(
                RssTopAction(label = "列表源", onClick = onShowListSrc),
                RssTopAction(label = "正文源", onClick = onShowContentSrc),
            ),
        )
        Column(Modifier.fillMaxWidth().padding(rssGap)) {
            BasicTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                textStyle = TextStyle(fontFamily = rssMonoFamily, fontSize = 13.sp, color = rssInk),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(rssCardRadius))
                    .background(rssSurface)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                decorationBox = { inner ->
                    if (query.isEmpty()) {
                        BasicText(
                            text = "输入分类 / 关键字开始调试",
                            style = TextStyle(fontFamily = rssSerifFamily, fontSize = 13.sp, color = rssTertiary),
                        )
                    }
                    inner()
                },
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(rssSurface)
                        .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) {
                            onStartSearch(query.ifBlank { "我的" })
                        }
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    BasicText(
                        text = "开始调试",
                        style = TextStyle(fontFamily = rssSerifFamily, fontSize = 13.sp, color = rssGold),
                    )
                }
                if (loading) {
                    BasicText(
                        text = "调试中…",
                        style = TextStyle(fontFamily = rssMonoFamily, fontSize = 12.sp, color = rssSecondary),
                    )
                }
            }
        }
        when {
            logs.isEmpty() && !loading -> RssEmptyState(
                title = "暂无调试日志",
                subtitle = "输入关键字拉取并解析源，规则与响应将逐行列在这里",
                modifier = Modifier.fillMaxSize(),
            )
            else -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = rssGap, vertical = rssGap),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(logs) { line ->
                    DebugLogLine(line)
                }
            }
        }
    }
}

/** 调试日志行：等宽字体，墨色正文；疑似错误行压朱砂着色。 */
@Composable
private fun DebugLogLine(line: String) {
    val isError = line.startsWith("ERROR:") || line.contains("失败") || line.contains("Exception")
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(rssSurface)
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        BasicText(
            text = line,
            style = TextStyle(
                fontFamily = rssMonoFamily,
                fontSize = 12.sp,
                color = if (isError) rssCinnabar else rssInk,
            ),
        )
    }
}
