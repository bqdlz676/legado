package io.legado.app.ci.screenshot

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import io.legado.app.ui.main.search.SearchField
import io.legado.app.ui.main.search.SearchFallbackBody
import io.legado.app.ui.main.search.SearchHistoryPanel
import io.legado.app.ui.main.search.SearchHotSource
import io.legado.app.ui.main.search.SearchInputBar
import io.legado.app.ui.main.search.SearchPagingState
import io.legado.app.ui.main.search.SearchResultItem
import io.legado.app.ui.main.search.SearchResultList
import io.legado.app.ui.main.search.SearchTokens
import org.junit.Rule
import org.junit.Test

/**
 * 搜索浮层快照帧 · Part A（历史 / 热门、有结果、空态、输入栏）。
 *
 * 出帧口径与 [ListItemsSnapshotPartA] 一致：只喂展示模型与空回调，不起 ViewModel、
 * 不接 Room / 网络 / 路由；结果列表传 `revealEnabled = false` 跳过 stagger 浮入，
 * 首帧即落定，避免动画初帧 alpha=0 把条目拍没。参数名 / 类型逐项对齐主源签名。
 * 帧文件名由 Paparazzi 按 包名_类名_方法名 生成。
 */
class SearchSnapshotPartA {

    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.NEXUS_5)

    /** 历史 + 热门空闲态：历史词条可点可删、热门词前置点，双区均由离线夹具文案撑起。 */
    @Test
    fun historyHotPanel() {
        paparazzi.snapshot {
            Frame {
                SearchHistoryPanel(
                    history = listOf("春秋", "左传", "庄子"),
                    hot = listOf("论语", "诗经", "楚辞"),
                    hotSource = SearchHotSource.USAGE,
                    onPick = {},
                    onRemove = {},
                    onClearHistory = {},
                )
            }
        }
    }

    /** 有结果态：三条文本结果，书名命中段朱砂字 + 暖金 30% 底；分页脚注空闲不渲染。 */
    @Test
    fun resultContent() {
        paparazzi.snapshot {
            Frame {
                SearchResultList(
                    results = listOf(
                        result("r1", "洛神赋", "曹植", "洛神 其形也，翩若惊鸿"),
                        result("r2", "洛阳伽蓝记", "杨衒之", "城南佛舍，条理井然"),
                        result("r3", "陶渊明集", "陶渊明", "归去来兮，田园将芜"),
                    ),
                    query = "洛",
                    blocking = false,
                    onItemClick = {},
                    paging = SearchPagingState.Idle,
                    hasMore = true,
                    onLoadMore = {},
                    onRetryLoadMore = {},
                    onOpenCompare = {},
                    revealEnabled = false,
                )
            }
        }
    }

    /** 空态：无匹配结果兜底正文，图标 + 一行引导文案，不留白、不挂重试。 */
    @Test
    fun emptyFallback() {
        paparazzi.snapshot {
            Frame {
                SearchFallbackBody(
                    message = SearchTokens.EMPTY_MESSAGE,
                    offline = false,
                    error = false,
                    actionLabel = null,
                    onAction = {},
                )
            }
        }
    }

    /** 输入栏空闲态：48dp 输入框 + 云灰 12sp 引导小字；未输入故不绘清除叉。 */
    @Test
    fun inputBarIdle() {
        paparazzi.snapshot {
            Frame {
                SearchInputBar(
                    query = "",
                    focused = false,
                    onQueryChange = {},
                    onSubmit = {},
                    onFocusChange = {},
                    onClear = {},
                    onCompositionChange = {},
                )
            }
        }
    }

    private fun result(
        id: String,
        title: String,
        author: String,
        snippet: String,
    ): SearchResultItem = SearchResultItem(
        id = id,
        title = title,
        author = author,
        snippet = snippet,
        field = SearchField.BOOK_TITLE,
    )

    @Composable
    private fun Frame(content: @Composable () -> Unit) {
        Box(
            modifier = Modifier.fillMaxSize().padding(20.dp),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.Top,
            ) {
                content()
            }
        }
    }
}
