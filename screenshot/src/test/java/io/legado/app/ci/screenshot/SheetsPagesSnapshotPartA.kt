package io.legado.app.ci.screenshot

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.sp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import io.legado.app.core.compute.card.watermark.mark.WatermarkKind
import io.legado.app.lib.dialogs.SelectItem
import io.legado.app.ui.book.read.sharecard.ShareCardInput
import io.legado.app.ui.book.read.sharecard.ShareCardPreviewSheet
import io.legado.app.ui.book.read.sharecard.ShareWatermarkConfig
import io.legado.app.ui.book.search.SourceCompareSheet
import io.legado.app.ui.book.read.ink.InkMoreMenuSheet
import io.legado.app.ui.components.HandleFileSheet
import io.legado.app.ui.components.InkBottomSheet
import io.legado.app.ui.components.InkHalfSheet
import io.legado.app.ui.main.bookshelf.ShelfCardActionSheet
import io.legado.app.ui.main.search.SourceCompareEntry
import io.legado.app.ui.main.search.SourceCompareSheetState
import io.legado.app.ui.main.search.SourceFailureEntry
import org.junit.Rule
import org.junit.Test

/**
 * Sheet / Page 快照帧 · Part A（半屏 Sheet 七件：组件壳三件 + 阅读菜单 / 书摘卡 / 换源对比 / 文件分发）。
 *
 * 出帧口径：只灌纯展示模型与空回调，不起 ViewModel / Room / 网络 / 路由；依赖宿主状态的入口一律空 lambda。
 * 每个调用点形参名 / 类型逐字对齐主源签名（见各帧注释依据），不猜默认值。帧文件名由 Paparazzi 按
 * 包名_类名_方法名 生成。
 *
 * 本批只写 Sheet/Page 域；`ScreensSnapshot*` 系列文件由并行单负责，本件不读不碰。
 */
class SheetsPagesSnapshotPartA {

    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.NEXUS_5)

    // ---- 组件壳：U6 半屏 InkHalfSheet ----

    /**
     * InkHalfSheet 在场态（open）。
     * 签名依据（ui/components/InkHalfSheet.kt:98-112）：
     * visible: Boolean；onDismiss: () -> Unit；modifier: Modifier = Modifier；
     * state: ComponentVisualState = DEFAULT；title: String = ""；source: String = ""；
     * model: HalfSheetContent? = null；onRetry: (() -> Unit)? = null；dialog: Boolean = false；
     * host: @Composable () -> Unit = {}；content: @Composable () -> Unit = {}；onLinkSelected: (String) -> Unit = {}。
     * 取 content 自定义槽（model=null → 走 content 分支），dialog=true 独立窗口承载，不挂宿主槽。
     */
    @Test
    fun halfSheetOpen() {
        paparazzi.snapshot {
            InkHalfSheet(
                visible = true,
                onDismiss = {},
                title = "字词释义",
                source = "《说文解字·口部》",
                dialog = true,
                content = { HalfSheetBody() },
            )
        }
    }

    // ---- 组件壳：磨砂半透底 InkBottomSheet ----

    /**
     * InkBottomSheet 在场态（open）。
     * 签名依据（ui/components/InkBottomSheet.kt:111-121）：
     * visible: Boolean；onDismiss: () -> Unit；modifier: Modifier = Modifier；
     * initialDetent: Float = ComponentPalette.SHEET_DETENT_MID；state: ComponentVisualState = DEFAULT；
     * title: String = ""；onRetry: (() -> Unit)? = null；content: @Composable () -> Unit（必填）。
     * state=DEFAULT → SheetSlot.Content 分支，content 槽直出示例行。
     */
    @Test
    fun bottomSheetOpen() {
        paparazzi.snapshot {
            InkBottomSheet(
                visible = true,
                onDismiss = {},
                title = "书架动作",
                content = { HalfSheetBody() },
            )
        }
    }

    // ---- 阅读壳「更多」菜单半屏 ----

    /**
     * InkMoreMenuSheet 在场态（open）。
     * 签名依据（回源 main 实测签名，ui/book/read/ink/InkMoreMenuSheet.kt）：
     * visible: Boolean；onDismiss: () -> Unit；onOpenContentEdit: () -> Unit；onOpenStyle: () -> Unit；
     * onOpenTypography: () -> Unit；onOpenHeaderFooter: () -> Unit。四个跳转入口全空 lambda，不拉起对应面板。
     * 旧 `onOpenShareCard` / `onAddBookmark` 已删，替换为排版 / 页眉页脚两入口。
     */
    @Test
    fun moreMenuSheetOpen() {
        paparazzi.snapshot {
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

    // ---- 书摘卡半屏（四要素展示） ----

    /**
     * 书摘卡预览半屏 [ShareCardPreviewSheet] 在场态（open，input 非空）。
     * 签名依据（回源 main 实测签名，ui/book/read/sharecard/ShareCardPreviewSheet.kt:64）：
     * visible: Boolean；input: ShareCardInput；watermark: ShareWatermarkConfig；
     * onDismiss: () -> Unit；onExport: (ShareWatermarkConfig) -> Unit；onCopyPlain: () -> Unit。
     * input 取离线夹具：书名 / 作者 / 章节 / 摘录 / 进度脚注五要素齐备；水印取角标小印档。
     * 旧 `InkShareCardSheet` / `ShareCardData` 已在生产侧删除，承载体为 sharecard 包预览件。
     */
    @Test
    fun shareCardSheetOpen() {
        paparazzi.snapshot {
            ShareCardPreviewSheet(
                visible = true,
                input = ShareCardInput(
                    bookTitle = "洛神赋",
                    author = "曹植",
                    chapterTitle = "卷一 · 洛神",
                    excerpt = "翩若惊鸿，婉若游龙。荣曜秋菊，华茂春松。",
                    progressText = "丙午年仲冬",
                ),
                watermark = ShareWatermarkConfig(
                    enabled = true,
                    kind = WatermarkKind.CornerStamp,
                    stampText = null,
                ),
                onDismiss = {},
                onExport = { _, _ -> },
                onCopyPlain = {},
            )
        }
    }

    // ---- 换源对比半屏 ----

    /**
     * SourceCompareSheet 在场态（open，含候选源 + 未响应清单）。
     * 签名依据（ui/book/search/SourceCompareSheet.kt:47-52）：
     * state: SourceCompareSheetState；onPick: (SourceCompareEntry) -> Unit；onDismiss: () -> Unit；
     * modifier: Modifier = Modifier。
     * 状态模型逐字段对齐 ui/main/search/SearchSourceCompare.kt:70-78 / 32-44 / 53-57。
     */
    @Test
    fun sourceCompareSheetOpen() {
        paparazzi.snapshot {
            SourceCompareSheet(
                state = SourceCompareSheetState(
                    bookKey = "洛神赋::曹植",
                    title = "洛神赋",
                    author = "曹植",
                    entries = listOf(
                        SourceCompareEntry(
                            sourceKey = "src-bj-1",
                            sourceName = "颍川文库",
                            elapsedMs = 320L,
                            chapterCount = 128,
                            latestChapter = "第 128 章 · 雪夜访戴",
                            updateTime = 1765440000000L,
                            completeness = 3,
                            matchedCount = 128,
                            arrived = true,
                            current = true,
                        ),
                        SourceCompareEntry(
                            sourceKey = "src-lz-2",
                            sourceName = "兰陵书舍",
                            elapsedMs = 860L,
                            chapterCount = 96,
                            latestChapter = "第 96 章 · 临渊羡鱼",
                            updateTime = 1765267200000L,
                            completeness = 2,
                            matchedCount = 96,
                            arrived = true,
                        ),
                    ),
                    recommendedKey = "src-bj-1",
                    selectedKey = "src-bj-1",
                    failedSources = listOf(
                        SourceFailureEntry(
                            sourceKey = "src-other-3",
                            sourceName = "散佚书源",
                            reason = "本轮未回源",
                        ),
                    ),
                ),
                onPick = {},
                onDismiss = {},
            )
        }
    }

    // ---- 文件分发动作面板 ----

    /**
     * HandleFileSheet 在场态（open，手动输入两弹窗均不挂出）。
     * 签名依据（ui/components/HandleFileSheet.kt:46-57）：
     * title: String；actions: List<SelectItem<Int>>；onAction: (SelectItem<Int>) -> Unit；
     * onCancel: () -> Unit；showManualDir: Boolean；showManualImg: Boolean；
     * onDismissManualDir: () -> Unit；onDismissManualImg: () -> Unit；onConfirmDir: (String) -> Unit；
     * onConfirmImg: (String) -> Unit。
     * actions 取两条示例动作；showManualDir / showManualImg=false 不叠加 ManualInputDialog。
     */
    @Test
    fun handleFileSheetOpen() {
        paparazzi.snapshot {
            HandleFileSheet(
                title = "打开方式",
                actions = listOf(
                    SelectItem(title = "选择文件", value = 0),
                    SelectItem(title = "手动输入目录", value = 1),
                ),
                onAction = {},
                onCancel = {},
                showManualDir = false,
                showManualImg = false,
                onDismissManualDir = {},
                onDismissManualImg = {},
                onConfirmDir = {},
                onConfirmImg = {},
            )
        }
    }

    // ---- 书架条目动作半屏 ----

    /**
     * ShelfCardActionSheet 在场态（open，book 非空）。
     * 签名依据（ui/main/bookshelf/ShelfCardActionSheet.kt:36-42）：
     * visible: Boolean；book: ShelfBookUi?；onShareCard: (ShelfBookUi) -> Unit；
     * onCompare: (ShelfBookUi) -> Unit；onDismiss: () -> Unit。
     * book 复用 ScreenshotFixtures 离线书架条目；两条动作回调空 lambda。
     */
    @Test
    fun shelfCardActionSheetOpen() {
        paparazzi.snapshot {
            ShelfCardActionSheet(
                visible = true,
                book = ScreenshotFixtures.books(1)[0],
                onPinBook = {},
                onExportAnnotations = {},
                onShareCard = {},
                onCompare = {},
                onDeleteBook = {},
                onDismiss = {},
            )
        }
    }

    /** 半屏示例正文槽：纯文字一行，字号 / 字族走组件内 Serif 兜底，不引外部字体加载。 */
    @Composable
    private fun HalfSheetBody() {
        BasicText(
            text = "示例正文：绢帛纸面，暖金细框，半屏内竖排留白。",
            style = TextStyle(
                fontFamily = FontFamily.Serif,
                fontSize = 14.sp,
            ),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
