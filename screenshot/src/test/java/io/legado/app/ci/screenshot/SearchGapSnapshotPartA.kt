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
import io.legado.app.ui.main.search.SearchInputBar
import io.legado.app.ui.main.search.SearchPagingState
import io.legado.app.ui.main.search.SearchResultItem
import io.legado.app.ui.main.search.SearchResultList
import io.legado.app.ui.main.search.SearchSkeletonList
import io.legado.app.ui.main.search.SearchTipBar
import io.legado.app.ui.main.search.SearchTokens
import org.junit.Rule
import org.junit.Test

/**
 * 搜索浮层缺口补齐快照帧 · SRG Part A（7 项缺口逐项出帧）。
 *
 * 出帧口径与 [SearchSnapshotPartA] 一致：只喂展示模型与空回调，不起 ViewModel、
 * 不接 Room / 网络 / 路由；结果列表传 `revealEnabled = false` 跳过 stagger 浮入，
 * 首帧即落定。大字体档帧经 `largeFont = true` 覆盖缝直接拍 72dp / 18sp 档，
 * 不依赖设备字体缩放配置。参数名 / 类型逐项对齐主源签名。
 * 帧文件名由 Paparazzi 按 包名_类名_方法名 生成。
 */
class SearchGapSnapshotPartA {

    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.NEXUS_5)

    /**
     * 缺口 G-1 空态：48dp 线性放大镜 + type_14「无匹配结果」+ type_12 建议副行，
     * 不是只有一句「无结果」。
     */
    @Test
    fun emptyStateMagnifier() {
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

    /**
     * 缺口 G-2 骨架屏：检索中 6 行骨架，每行 24dp 图标位 + 60%/40% 两条文字条，
     * 骨架灰底；不是 1 行或转圈。骨架块圆角取 r_8。
     */
    @Test
    fun skeletonListSixRows() {
        paparazzi.snapshot {
            Frame {
                SearchSkeletonList()
            }
        }
    }

    /**
     * 缺口 G-3 顶部提示条：40dp 高，朱砂 30% 透底 + 朱砂 type_12 字，
     * 右端 48dp 触控位预留（本帧无动作，空位不挂点击）。
     */
    @Test
    fun tipBar40dp() {
        paparazzi.snapshot {
            FullBleedFrame {
                SearchTipBar(message = SearchTokens.OFFLINE_MESSAGE)
            }
        }
    }

    /**
     * 缺口 G-4 2.0x 大字体档：结果行高 72dp、书名 18sp；
     * 对比 1x 档 56dp / 14sp，行高按字体缩放因子分档，不是死 56dp。
     */
    @Test
    fun largeFontRow72dp() {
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
                    largeFont = true,
                )
            }
        }
    }

    /**
     * 缺口 G-5 高亮底圆角：命中段朱砂字 + 暖金 30% 底，底色 4dp 圆角
     * （drawBehind 按布局测量逐段绘制，不用整行 background）。
     */
    @Test
    fun highlightRoundedBg() {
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
                    largeFont = false,
                )
            }
        }
    }

    /**
     * 缺口 G-6 圆角成员 r_12：输入框轮廓 12dp 圆角（r_8 落点见骨架帧骨架块）。
     */
    @Test
    fun inputBarRadius12() {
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

    /**
     * 缺口 G-7 输入框内边距：内容左右 12dp（sp_12），放大镜槽位与文字不贴边。
     */
    @Test
    fun inputBarContentPadding12() {
        paparazzi.snapshot {
            Frame {
                SearchInputBar(
                    query = "洛",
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

    @Composable
    private fun FullBleedFrame(content: @Composable () -> Unit) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                content()
            }
        }
    }
}
