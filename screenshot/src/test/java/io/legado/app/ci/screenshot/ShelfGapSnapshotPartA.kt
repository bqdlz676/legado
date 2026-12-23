package io.legado.app.ci.screenshot

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.main.bookshelf.BookshelfScreen
import io.legado.app.ui.main.bookshelf.ShelfBookCard
import io.legado.app.ui.main.bookshelf.ShelfCardActionSheet
import io.legado.app.ui.main.bookshelf.ShelfState
import io.legado.app.ui.main.bookshelf.rememberShelfParallaxState
import io.legado.app.ui.main.search.SearchUiState
import org.junit.Rule
import org.junit.Test

/**
 * S1G 八件缺口补帧：每项至少一帧，帧内状态由播种位（seed* / override）钉在确定可视态，
 * 不起数据库订阅、不跳转、不读偏好；纯展示模型 + 空回调。
 *
 * 帧口径：
 * - shelfExportMenu：动作半屏在场态，置顶 / 导出批注集 / 删除三行可见；
 * - shelfOpenFlyIn：点进飞来满屏中段，字粒散开 + 正文骨架浮现层；
 * - shelfHoverLift：指针悬浮态，阴影换 hover 档并抬升；
 * - shelfHighScaleTier：2.0x 高档外观，作者名折叠、只留章节行；
 * - shelfSpineEmpty：空架书脊线稿（96dp 轮廓，非文字提示）；
 * - shelfOfflineSecondary：离线空架，重试文字次按钮（宿主层）；
 * - shelfTilt8：按压态前倾 8°（R-S-934 点击加深档）；
 * - shelfMicaBackdrop：Mica 背景层（纸白 + 暖金磨砂染 + 受光 + 颗粒）衬在卡片下层。
 */
class ShelfGapSnapshotPartA {

    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.NEXUS_5)

    @Test
    fun shelfExportMenu() {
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

    @Test
    fun shelfOpenFlyIn() {
        paparazzi.snapshot {
            CardFrame(seedOpening = true)
        }
    }

    @Test
    fun shelfHoverLift() {
        paparazzi.snapshot {
            CardFrame(seedHovered = true)
        }
    }

    @Test
    fun shelfHighScaleTier() {
        paparazzi.snapshot {
            CardFrame(authorHiddenOverride = true)
        }
    }

    @Test
    fun shelfSpineEmpty() {
        paparazzi.snapshot {
            BookshelfScreen(
                state = ShelfState.EMPTY,
                books = emptyList(),
                newBookCount = 0,
                onOpenBook = {},
                onImport = {},
                onDeleteBook = {},
                onRetry = {},
                searchUiState = SearchUiState(),
                onAttachSearch = { _, _ -> },
                onDetachSearch = {},
                onQueryChange = {},
                onSubmitSearch = {},
                onPickHistory = {},
                onRemoveHistory = {},
                onClearHistory = {},
                onClearQuery = {},
                onOpenSearchItem = {},
                onRetrySearch = {},
                onLoadMore = {},
                onRetryLoadMore = {},
            )
        }
    }

    @Test
    fun shelfOfflineSecondary() {
        paparazzi.snapshot {
            BookshelfScreen(
                state = ShelfState.OFFLINE,
                books = emptyList(),
                newBookCount = 0,
                onOpenBook = {},
                onImport = {},
                onDeleteBook = {},
                onRetry = {},
                searchUiState = SearchUiState(),
                onAttachSearch = { _, _ -> },
                onDetachSearch = {},
                onQueryChange = {},
                onSubmitSearch = {},
                onPickHistory = {},
                onRemoveHistory = {},
                onClearHistory = {},
                onClearQuery = {},
                onOpenSearchItem = {},
                onRetrySearch = {},
                onLoadMore = {},
                onRetryLoadMore = {},
            )
        }
    }

    @Test
    fun shelfTilt8() {
        paparazzi.snapshot {
            CardFrame(seedPressed = true)
        }
    }

    @Test
    fun shelfMicaBackdrop() {
        paparazzi.snapshot {
            BookshelfScreen(
                state = ShelfState.CONTENT,
                books = ScreenshotFixtures.books(6),
                newBookCount = 2,
                onOpenBook = {},
                onImport = {},
                onDeleteBook = {},
                onRetry = {},
                searchUiState = SearchUiState(),
                onAttachSearch = { _, _ -> },
                onDetachSearch = {},
                onQueryChange = {},
                onSubmitSearch = {},
                onPickHistory = {},
                onRemoveHistory = {},
                onClearHistory = {},
                onClearQuery = {},
                onOpenSearchItem = {},
                onRetrySearch = {},
                onLoadMore = {},
                onRetryLoadMore = {},
            )
        }
    }

    /** 单卡帧：固定卡片宽度，播种按压 / 悬浮 / 点进 / 高档外观。 */
    @androidx.compose.runtime.Composable
    private fun CardFrame(
        seedPressed: Boolean = false,
        seedHovered: Boolean = false,
        seedOpening: Boolean = false,
        authorHiddenOverride: Boolean? = null,
    ) {
        val parallaxState = rememberShelfParallaxState(enabled = false)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(ComponentTokens.bgPage),
            contentAlignment = Alignment.Center,
        ) {
            Box(modifier = Modifier.width(150.dp)) {
                ShelfBookCard(
                    book = ScreenshotFixtures.books(1)[0],
                    index = 0,
                    parallax = 0f,
                    parallaxState = parallaxState,
                    reduceMotion = false,
                    onOpen = {},
                    onDelete = {},
                    onActionMenu = {},
                    seedPressed = seedPressed,
                    seedHovered = seedHovered,
                    seedOpening = seedOpening,
                    authorHiddenOverride = authorHiddenOverride,
                )
            }
        }
    }
}
