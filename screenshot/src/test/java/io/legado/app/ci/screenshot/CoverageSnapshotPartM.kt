package io.legado.app.ci.screenshot

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import io.legado.app.core.host.bookseal.BooksealStage
import io.legado.app.data.entities.BookSourcePart
import io.legado.app.ui.association.AssociationImportSheet
import io.legado.app.ui.association.ImportRowUi
import io.legado.app.ui.book.read.ink.InkMoreMenuSheet
import io.legado.app.ui.book.source.manage.ManageSheet
import io.legado.app.ui.book.source.manage.ManageSheets
import io.legado.app.ui.book.source.manage.SourceManageScreen
import io.legado.app.ui.book.source.manage.SourceManageUiState
import io.legado.app.ui.components.dialog.CodeMenuActionUi
import io.legado.app.ui.components.dialog.CodeViewDialog
import io.legado.app.ui.components.dialog.CodeViewState
import io.legado.app.ui.components.viewlayer.VideoPlayerShell
import io.legado.app.ui.components.viewlayer.VideoPlayerShellState
import io.legado.app.ui.main.bookshelf.BooksealBridge
import io.legado.app.ui.main.bookshelf.BooksealSheet
import io.legado.app.ui2.reader.menu.MenuTab
import io.legado.app.ui2.reader.menu.ReaderMenuState
import io.legado.app.ui2.shelfpage.state.ShelfUiState
import io.legado.app.ui2.shelfpage.view.ShelfStates
import io.legado.app.ui2.skin.compose.SkinProvider
import io.legado.app.ui2.skin.spec.BuiltinSkins
import io.legado.app.ui2.toolpage.ToolPageChrome
import io.legado.app.ui2.toolpage.ToolPageShell
import io.legado.app.ui2.toolpage.ToolPageState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * 帧覆盖补批 · M 组：工具页 / 播放器 / 导入 / 半屏提示页 12 帧。
 * 只灌纯展示模型与空回调，不起 ViewModel / Room / 网络 / 路由 / 平台服务；形参名类型逐项对齐主源签名。
 * 空回调桩 [NoopManageCallbacks] / [NoopManageActions] 复用 PartF 内享版，本文件不再声明第二份。
 * 皮肤统一走 [SkinProvider]（animate = false），明暗各半：奇数帧暗肤 silkInkGold，偶数帧亮肤 ricePaperPure。
 */
class CoverageSnapshotPartM {

    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.NEXUS_5)

    // ─────────────────────────── WebView 工具页三档 ───────────────────────────

    /** 就绪档：锚点 ToolPageShell.kt:103 / Ready 档 ToolPageShell.kt:42。 */
    @Test
    fun covM_webViewReady() {
        val skin = BuiltinSkins.silkInkGold
        val chrome = ToolPageChrome(title = "网页阅读", state = ToolPageState.Ready)
        assertEquals(ToolPageState.Ready, chrome.state)
        assertTrue("就绪帧标题不应为空", chrome.title.isNotBlank())
        paparazzi.snapshot {
            SkinProvider(skin = skin, animate = false) { ToolPageShell(chrome = chrome) }
        }
    }

    /** 加载档：锚点 Loading ToolPageShell.kt:33 / 浮层文案 message ToolPageShell.kt:74。 */
    @Test
    fun covM_webViewLoading() {
        val skin = BuiltinSkins.ricePaperPure
        val chrome = ToolPageChrome(title = "网页阅读", state = ToolPageState.Loading, message = "加载中…")
        assertEquals(ToolPageState.Loading, chrome.state)
        assertTrue("加载帧浮层文案不应为空", chrome.message.isNotBlank())
        paparazzi.snapshot {
            SkinProvider(skin = skin, animate = false) { ToolPageShell(chrome = chrome) }
        }
    }

    /** 失败可重试档：锚点 Error ToolPageShell.kt:36 / onRetry ToolPageShell.kt:76。 */
    @Test
    fun covM_webViewError() {
        val skin = BuiltinSkins.silkInkGold
        val chrome = ToolPageChrome(
            title = "网页阅读",
            state = ToolPageState.Error,
            message = "网页加载失败，请检查网络后重试",
            onRetry = {},
        )
        assertEquals(ToolPageState.Error, chrome.state)
        assertTrue("失败帧错误文案不应为空", chrome.message.isNotBlank())
        paparazzi.snapshot {
            SkinProvider(skin = skin, animate = false) { ToolPageShell(chrome = chrome) }
        }
    }

    // ─────────────────────────── 视频播放外壳两档 ───────────────────────────

    /** 就绪档：锚点 VideoPlayerShellState ViewLayerVideo.kt:66 / VideoPlayerShell ViewLayerVideo.kt:93。 */
    @Test
    fun covM_videoPlayerReady() {
        val skin = BuiltinSkins.ricePaperPure
        val state = VideoPlayerShellState(
            titleLabel = "洛神观影",
            playing = true,
            currentLabel = "01:12",
            totalLabel = "04:30",
            progress = 0.27f,
            episodes = listOf("第一集", "第二集"),
            selectedEpisode = 0,
            resolutionLabel = "1080P",
        )
        assertTrue("就绪帧应处于播放中", state.playing)
        assertEquals("就绪帧应出两集选集", 2, state.episodes.size)
        assertTrue("进度应落在 0..1 区间", state.progress in 0f..1f)
        paparazzi.snapshot {
            SkinProvider(skin = skin, animate = false) { VideoPlayerShell(state = state) }
        }
    }

    /** 无视频档：锚点 emptyEpisodes ViewLayerVideo.kt:82。 */
    @Test
    fun covM_videoPlayerEmpty() {
        val skin = BuiltinSkins.silkInkGold
        val state = VideoPlayerShellState(titleLabel = "洛神观影", emptyEpisodes = true)
        assertTrue("无视频帧应落空选集档", state.emptyEpisodes)
        assertTrue("无视频帧选集表应为空", state.episodes.isEmpty())
        paparazzi.snapshot {
            SkinProvider(skin = skin, animate = false) { VideoPlayerShell(state = state) }
        }
    }

    // ─────────────────────────── 代码编辑对话框 ───────────────────────────

    /** 可写编辑对话框：锚点 CodeViewState CodeViewDialog.kt:30 / CodeViewDialog CodeViewDialog.kt:41。 */
    @Test
    fun covM_codeEditDialog() {
        val skin = BuiltinSkins.ricePaperPure
        val state = CodeViewState(
            title = "代码编辑",
            code = "// 章节规则示例\n@chapterList\npattern = chapter",
            readOnly = false,
            previewVisible = false,
            previewChecked = false,
            positionProgress = 0,
            menuActions = listOf(
                CodeMenuActionUi("search", "搜索", true),
                CodeMenuActionUi("fullscreen", "全屏", true),
            ),
        )
        assertFalse("编辑帧编辑器应可写", state.readOnly)
        assertEquals("编辑帧应出两个菜单动作", 2, state.menuActions.size)
        assertTrue("编辑帧代码正文不应为空", state.code.isNotBlank())
        paparazzi.snapshot {
            SkinProvider(skin = skin, animate = false) {
                CodeViewDialog(
                    state = state,
                    onPositionChange = {},
                    onPreviewToggle = {},
                    onCodeChange = {},
                    onAction = {},
                    onDismiss = {},
                )
            }
        }
    }

    // ─────────────────────────── 在线导入两档 ───────────────────────────

    /** 就绪档：锚点 ManageSheet.OnlineImport SourceManageState.kt:49 / ManageSheets SourceManageSheets.kt:50。 */
    @Test
    fun covM_onLineImportReady() {
        val skin = BuiltinSkins.silkInkGold
        val state = SourceManageUiState(loading = false, sheet = ManageSheet.OnlineImport)
        assertEquals(ManageSheet.OnlineImport, state.sheet)
        paparazzi.snapshot {
            SkinProvider(skin = skin, animate = false) {
                ManageSheets(state = state, callbacks = NoopManageCallbacks, actions = NoopManageActions)
            }
        }
    }

    /** 失败态：锚点 AssociationImportSheet AssociationImportHost.kt:116 / 错误分支 AssociationImportHost.kt:163。 */
    @Test
    fun covM_onLineImportError() {
        val skin = BuiltinSkins.ricePaperPure
        val rows = emptyList<ImportRowUi>()
        val error = "书源链接解析失败，请检查地址后重试"
        assertTrue("失败帧错误文案不应为空", error.isNotBlank())
        assertTrue("失败帧条目表应为空", rows.isEmpty())
        paparazzi.snapshot {
            SkinProvider(skin = skin, animate = false) {
                AssociationImportSheet(
                    title = "在线导入",
                    rows = rows,
                    loading = false,
                    error = error,
                    emptyMessage = "无可导入条目",
                    selectCount = 0,
                    total = 0,
                    importLabel = "导入",
                    onToggle = { _, _ -> },
                    onToggleAll = {},
                    onOpen = {},
                    onImport = {},
                    onDismiss = {},
                )
            }
        }
    }

    // ─────────────────────────── 书架藏书印半屏 ───────────────────────────

    /** 藏书印打开态：锚点 BooksealSheet BooksealSheet.kt:46 / BooksealStage.Empty BooksealModel.kt:73。 */
    @Test
    fun covM_booksealSheet() {
        val skin = BuiltinSkins.silkInkGold
        val bridge = BooksealBridge()
        assertEquals(BooksealStage.Empty, bridge.stage())
        assertTrue("未落印帧印面快照应为空", bridge.snapshot().impression == null)
        paparazzi.snapshot {
            SkinProvider(skin = skin, animate = false) { BooksealSheet(visible = true, onDismiss = {}) }
        }
    }

    // ─────────────────────────── 书源管理离线横幅 ───────────────────────────

    /** 非空 + 离线横幅：锚点 showOfflineBanner SourceManageState.kt:162 / SourceManageScreen SourceManageScreen.kt:168。 */
    @Test
    fun covM_offlineBannerSourceManage() {
        val skin = BuiltinSkins.ricePaperPure
        val sources = listOf(
            BookSourcePart(
                bookSourceUrl = "https://lanting.example/source",
                bookSourceName = "兰亭辑源",
                bookSourceGroup = "经史",
                enabled = true,
            ),
            BookSourcePart(
                bookSourceUrl = "https://taoyuan.example/source",
                bookSourceName = "陶靖节源",
                bookSourceGroup = "别集",
                enabled = true,
            ),
        )
        val state = SourceManageUiState(loading = false, offline = true, items = sources)
        assertTrue("离线且有缓存条目时应出离线横幅", state.showOfflineBanner)
        assertEquals("横幅帧应出两条缓存条目", 2, state.items.size)
        paparazzi.snapshot {
            SkinProvider(skin = skin, animate = false) {
                SourceManageScreen(state = state, callbacks = NoopManageCallbacks, actions = NoopManageActions)
            }
        }
    }

    // ─────────────────────────── 书架离线提示 ───────────────────────────

    /** 断网横幅在场：锚点 ShelfStates ShelfStates.kt:32 / 断网分支 ShelfStates.kt:76。 */
    @Test
    fun covM_shelfOfflineNotice() {
        val skin = BuiltinSkins.silkInkGold
        val state = ShelfUiState.Error(reason = "网络不可用", retryable = true, offline = true)
        assertTrue("书架帧应标记为断网", state.offline)
        paparazzi.snapshot {
            SkinProvider(skin = skin, animate = false) { ShelfStates(state = state, onEvent = {}) }
        }
    }

    // ─────────────────────────── 阅读菜单「更多」半屏 ───────────────────────────

    /** 更多 Sheet 打开态：锚点 InkMoreMenuSheet InkMoreMenuSheet.kt:42 / ReaderMenuState.show ReaderMenuState.kt:26。 */
    @Test
    fun covM_readerMenuMoreSheet() {
        val skin = BuiltinSkins.ricePaperPure
        val menu = ReaderMenuState.Closed.show(MenuTab.Settings)
        assertTrue("更多菜单帧应处于展开态", menu.visible)
        assertEquals(MenuTab.Settings, menu.tab)
        paparazzi.snapshot {
            SkinProvider(skin = skin, animate = false) {
                InkMoreMenuSheet(
                    visible = menu.visible,
                    onDismiss = {},
                    onOpenContentEdit = {},
                    onOpenStyle = {},
                    onOpenTypography = {},
                    onOpenHeaderFooter = {},
                )
            }
        }
    }
}
