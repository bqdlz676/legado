package io.legado.app.ci.screenshot

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import io.legado.app.ui.book.read.ink.InkBottomBar
import io.legado.app.ui.book.read.ink.InkMoreMenuSheet
import org.junit.Rule
import org.junit.Test

/**
 * 阅读页快照帧 · Part A（正文页 / 菜单唤起态 / 目录态）。
 *
 * 出帧口径：只灌纯展示模型与空回调，不起 ViewModel / Room / 网络 / 路由；引擎分页链路
 * （`TextPage` / `ChapterProvider` / `ContentTextView`）在 Paparazzi 环境不可构造，
 * 正文与目录走 [ReaderPreviewBody] / [ReaderPreviewCatalog] 纯 Compose 镜像；
 * 底栏与更多菜单复用生产侧既有 Compose 件（签名逐项对齐主源）。帧文件名由 Paparazzi
 * 按 包名_类名_方法名 生成。
 *
 * 缺口口径：引擎自绘正文（竖排列布局 / 逐列命中 / 翻页掀角）本批不入帧，详见
 * `docs/研究/接线/接线-RD.md` 缺口台账。
 */
class ReaderSnapshotPartA {

    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.NEXUS_5)

    /**
     * 正文页：有正文文字、页眉章名 / 书名、头部时间电量、尾部章序 / 页码 / 进度。
     * 数据来源 [ReaderPreviewFixtures.bodyPage]；电量在头部右槽，进度百分比在尾部右槽。
     */
    @Test
    fun readerBodyPage() {
        paparazzi.snapshot {
            ReaderPreviewBody(ReaderPreviewFixtures.bodyPage())
        }
    }

    /**
     * 菜单唤起态：纸面磨砂遮罩 + 底部工具条 + 「更多」半屏条目。
     *
     * 签名依据：
     * - [InkBottomBar]（ui/book/read/ink/InkBottomBar.kt:43-56）：visible / progress /
     *   onCatalog / onTts / onMenu / onParallelReading / onSeek / modifier；
     * - [InkMoreMenuSheet]（ui/book/read/ink/InkMoreMenuSheet.kt:35-42）：visible /
     *   onDismiss / onOpenContentEdit / onOpenStyle / onOpenShareCard / onAddBookmark。
     * 遮罩磨砂由 [InkMoreMenuSheet] 内复用的 `InkHalfSheet` 遮罩层承担，本帧不另画模糊层。
     */
    @Test
    fun readerMenuOverlay() {
        paparazzi.snapshot {
            Box(modifier = Modifier.fillMaxSize()) {
                InkBottomBar(
                    visible = true,
                    progress = 0.35f,
                    onCatalog = {},
                    onTts = {},
                    onMenu = {},
                    onParallelReading = {},
                    onSeek = {},
                )
                InkMoreMenuSheet(
                    visible = true,
                    onDismiss = {},
                    onOpenContentEdit = {},
                    onOpenStyle = {},
                    onOpenShareCard = {},
                    onAddBookmark = {},
                )
            }
        }
    }

    /**
     * 目录态：标题行 + 章节条目列，当前章暖金序号 / 朱砂字。
     * 条目由生产纯逻辑 [io.legado.app.ui.book.read.ink.InkTocBuilder] 消歧与定位后
     * 灌入 [ReaderPreviewCatalog]；生产目录仍是旧 Fragment / Adapter，Compose 目录壳
     * 未接，本帧为预览镜像，缺口见回执台账。
     */
    @Test
    fun readerCatalog() {
        paparazzi.snapshot {
            ReaderPreviewCatalog(ReaderPreviewFixtures.tocEntries())
        }
    }
}
