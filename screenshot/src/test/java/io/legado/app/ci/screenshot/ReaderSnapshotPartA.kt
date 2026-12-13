package io.legado.app.ci.screenshot

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import io.legado.app.ui.book.read.ink.D20TocPanel
import io.legado.app.ui.book.read.ink.InkBottomBar
import io.legado.app.ui.book.read.ink.InkMoreMenuSheet
import org.junit.Rule
import org.junit.Test

/**
 * 阅读页快照帧 · Part A（正文页 / 菜单唤起态 / 目录态）。
 *
 * 出帧口径：只灌纯展示模型与空回调，不起 ViewModel / Room / 网络 / 路由；引擎分页链路
 * （`TextPage` / `ChapterProvider` / `ContentTextView`）在 Paparazzi 环境不可构造，
 * 正文走 [ReaderPreviewBody] 纯 Compose 镜像，目录态挂载生产 `D20TocPanel`；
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
     * 签名依据（回源 main 实测签名）：
     * - [InkBottomBar]（ui/book/read/ink/InkBottomBar.kt）：visible / progress /
     *   onCatalog / onTts / onMenu / onSeek / modifier / ttsLabel；旧 `onParallelReading` 已删；
     * - [InkMoreMenuSheet]（ui/book/read/ink/InkMoreMenuSheet.kt）：visible / onDismiss /
     *   onOpenContentEdit / onOpenStyle / onOpenTypography / onOpenHeaderFooter；旧
     *   `onOpenShareCard` / `onAddBookmark` 已删，替换为排版 / 页眉页脚两入口。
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
                    onSeek = {},
                )
                InkMoreMenuSheet(
                    visible = true,
                    onDismiss = {},
                    onOpenContentEdit = {},
                    onOpenStyle = {},
                    onOpenTypography = {},
                    onOpenHeaderFooter = {},
                )
            }
        }
    }

    /**
     * 目录态：标题行 + 章节条目列，当前章暖金序号 / 朱砂字。
     * 直接挂载生产 Compose 目录壳 [D20TocPanel]；章节行由生产纯逻辑
     * [D20TocPanelModel.build] 从 [D20TocPanelModel.RawChapter] 装配，当前章下标经
     * `D20TocState.select(2)` 定位。旧 `InkTocBuilder` / url 定位在生产侧已无承接物，
     * 原 url 消歧口径不再入帧，缺口见回执台账。
     */
    @Test
    fun readerCatalog() {
        paparazzi.snapshot {
            D20TocPanel(
                state = ReaderPreviewFixtures.tocState(),
                onPick = {},
            )
        }
    }
}
