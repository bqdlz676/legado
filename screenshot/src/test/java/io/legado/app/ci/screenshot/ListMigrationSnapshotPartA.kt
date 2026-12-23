package io.legado.app.ci.screenshot

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.Composable
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import io.legado.app.ui.components.list.ChapterRow
import io.legado.app.ui.components.list.ChapterVariant
import io.legado.app.ui.components.list.CoverCell
import io.legado.app.ui.components.list.CoverCellVariant
import io.legado.app.ui.components.list.InfoAction
import io.legado.app.ui.components.list.InfoLeading
import io.legado.app.ui.components.list.InfoRow
import io.legado.app.ui.components.list.TextCard
import org.junit.Rule
import org.junit.Test

/**
 * 列表迁移首批（ADPM · PartA）站点行快照。
 *
 * 五个已迁站点各出一帧，离线夹具文案，不起 ViewModel / 网络 / 路由 / 数据库；封面与图标画笔
 * 留空，组件自画占位底衬兜底。帧上结构与适配器喂入组件的形参一一对应：
 * - 书签（toc/BookmarkAdapter）→ F5 [TextCard]
 * - 高亮（toc/HighlightAdapter）→ F5 [TextCard] + 左侧色条
 * - 缓存下载（cache/CacheAdapter）→ F4 [InfoRow]（起停 / 导出动作 + 进度）
 * - 换封面（changecover/CoverAdapter）→ F8 [CoverCell]
 * - PDF 大纲（toc/PdfOutlineAdapter）→ F7 [ChapterRow]
 */
class ListMigrationSnapshotPartA {

    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.NEXUS_5)

    /** 书签列表行：章节名 + 书目 + 摘录两行。 */
    @Test
    fun bookmarkAdapterRow() {
        paparazzi.snapshot {
            Frame {
                TextCard(
                    title = "兰亭集序 · 永和九年",
                    lines = listOf("王羲之", "仰观宇宙之大，俯察品类之盛"),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }

    /** 高亮标注行：章节名 + 书目 + 备注，左侧色条取高亮色。 */
    @Test
    fun highlightAdapterRow() {
        paparazzi.snapshot {
            Frame {
                TextCard(
                    title = "归去来兮辞 · 序",
                    lines = listOf("田园将芜胡不归", "为官不易，记此为念"),
                    accentBar = Color(0xFFC24A4A),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }

    /** 缓存下载行：书名 / 作者 / 进度与导出消息，起停 + 导出动作槽。 */
    @Test
    fun cacheAdapterRow() {
        paparazzi.snapshot {
            Frame {
                InfoRow(
                    title = "洛神赋",
                    subtitle = "作者：曹植",
                    lines = listOf("已下载 8/12", "导出完成"),
                    leading = InfoLeading.NONE,
                    actions = setOf(InfoAction.PLAY, InfoAction.EXPORT),
                    actionLabel = "导出",
                    progress = 0.66f,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }

    /** 换封面候选格：横幅封面占位 + 书源名。 */
    @Test
    fun coverAdapterRow() {
        paparazzi.snapshot {
            Frame {
                CoverCell(
                    title = "起点中文网",
                    variant = CoverCellVariant.COVER_BANNER,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }

    /** PDF 大纲行：标题 + 页码副行 + 可折叠箭头。 */
    @Test
    fun pdfOutlineAdapterRow() {
        paparazzi.snapshot {
            Frame {
                ChapterRow(
                    title = "卷一 · 上阕",
                    tag = "第 12 页",
                    expandable = true,
                    variant = ChapterVariant.LIST,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }

    @Composable
    private fun Frame(content: @Composable () -> Unit) {
        Box(
            modifier = Modifier.fillMaxSize().padding(20.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.Center,
            ) {
                content()
            }
        }
    }
}
