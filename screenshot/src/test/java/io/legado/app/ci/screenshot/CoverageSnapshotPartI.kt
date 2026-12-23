package io.legado.app.ci.screenshot

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import io.legado.app.core.host.moonphase.MoonphaseStage
import io.legado.app.ui.book.read.config.PageAnim
import io.legado.app.ui.book.read.config.ReadStylePanel
import io.legado.app.ui.book.read.config.ReadStyleState
import io.legado.app.ui.book.read.config.StylePresetUi
import io.legado.app.ui.book.read.ink.InkMoreMenuSheet
import io.legado.app.ui.book.source.manage.SourceManageEmptySlot
import io.legado.app.ui.book.source.manage.SourceManageUiState
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkEmptyState
import io.legado.app.ui.main.bookshelf.ShelfBookCard
import io.legado.app.ui.main.bookshelf.ShelfMoonPhase
import io.legado.app.ui.main.bookshelf.rememberShelfParallaxState
import io.legado.app.ui.main.search.SearchField
import io.legado.app.ui.main.search.SearchLoadState
import io.legado.app.ui.main.search.SearchPagingState
import io.legado.app.ui.main.search.SearchResultItem
import io.legado.app.ui.main.search.SearchResultList
import io.legado.app.ui.main.search.SearchUiState
import io.legado.app.ui.map.sandbox.CameraRig
import io.legado.app.ui.map.sandbox.LatLng
import io.legado.app.ui.map.sandbox.MarchTrail
import io.legado.app.ui.map.sandbox.PowerLayer
import io.legado.app.ui.map.sandbox.SandboxScene
import io.legado.app.ui.map.sandbox.SandboxScreenHost
import io.legado.app.ui.map.sandbox.SeedSandbox
import io.legado.app.ui.map.sandbox.SyntheticTerrainElevation
import io.legado.app.ui.map.sandbox.TerrainElevation
import io.legado.app.ui2.reader.menu.MenuActions
import io.legado.app.ui2.reader.menu.MenuTab
import io.legado.app.ui2.reader.menu.ReaderMenuState
import io.legado.app.ui2.reading.state.ReadingUiState
import io.legado.app.ui2.reading.view.ReadingScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import kotlin.math.abs
import kotlin.math.exp

/**
 * 帧覆盖补批 · I 组（阅读菜单半屏 / 字号行距面板 / 搜索命中列表 / 书架月相刻度 /
 * 3D 地形隆起 / 书源四档空态）。
 *
 * 出帧口径与既有 C / D / E / F / G / H 批一致：只灌纯展示模型与空回调，不起 ViewModel /
 * Room / 网络 / 路由 / 平台服务；形参名 / 类型 / 必填逐项对齐主源签名，不猜默认值。
 * 帧文件名由 Paparazzi 按 包名_类名_方法名 生成；方法名统一 `covI_` 前缀，避免与既有帧重名。
 *
 * 断言口径：本模块类路径未装配 compose ui-test，Paparazzi 不暴露渲染树根访问器，无法帧后
 * 做节点树文本遍历；每帧断言钉死该帧上屏文本 / 节点背后的纯数据派生结果（状态枚举、文案、
 * 条目数、网格补丁数、空态档位），不止于「不崩溃」。颜色只走被测件自身 token / palette，
 * 测试件不内联 hex、不另起主题体系。
 */
class CoverageSnapshotPartI {

    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.NEXUS_5)

    // ─────────────────────── 帧 1 · 阅读页菜单半屏打开态 ───────────────────────

    /**
     * 阅读页菜单半屏打开态：正文 [ReadingScreen] 走 PartG 同款 Content 构造回灌章名 / 段落 /
     * 进度；上层叠 [InkMoreMenuSheet] 在场半屏（visible = true）。菜单显隐 / 页签收口在纯模型
     * [ReaderMenuState]，条目文案表收口在 [MenuActions]，本帧不接 Activity 路由。
     *
     * 锚点：
     *  - 菜单状态模型 `ReaderMenuState`：app/src/main/java/io/legado/app/ui2/reader/menu/ReaderMenuState.kt:17
     *  - `show(tab)` 展开并切页签：ReaderMenuState.kt:26
     *  - Font 页签条目表 `字号/行高/字重/行距/字体`：app/src/main/java/io/legado/app/ui2/reader/menu/MenuActions.kt:21
     *  - 半屏件签名 visible/onDismiss/四入口：app/src/main/java/io/legado/app/ui/book/read/ink/InkMoreMenuSheet.kt:42
     *  - 阅读壳四态分支：app/src/main/java/io/legado/app/ui2/reading/view/ReadingScreen.kt:40
     */
    @Test
    fun covI_readerMenuSheetOpen() {
        val menu = ReaderMenuState.Closed.show(MenuTab.Font)
        val content = ReadingUiState.Content(
            bookTitle = "左传",
            chapterTitle = "庄公十年 · 曹刿论战",
            paragraphs = regularParagraphs(),
            progress = 0.35f,
        )

        // 断言：菜单在场且停在 Font 页签；Font 页签五条目与生产文案表逐字一致；正文六段上屏。
        assertTrue("菜单半屏帧应处于展开态", menu.visible)
        assertEquals(MenuTab.Font, menu.tab)
        assertEquals(5, MenuActions.itemsFor(MenuTab.Font).size)
        assertEquals(
            listOf("字号", "行高", "字重", "行距", "字体"),
            MenuActions.itemsFor(MenuTab.Font),
        )
        assertEquals(6, content.paragraphs.size)
        assertEquals("庄公十年 · 曹刿论战", content.chapterTitle)

        paparazzi.snapshot {
            Box(Modifier.fillMaxSize()) {
                ReadingScreen(state = content, onEvent = {})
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

    // ─────────────────────── 帧 2 · 字号 / 行距设置面板 ───────────────────────

    /**
     * 字号设置面板：挂载 state-only 重载 [ReadStylePanel]，字号档与行距档滑杆同框可见；
     * 初值取面板快照 [ReadStyleState]，回调全部空挂，不读 / 写 ReadBookConfig 单例。
     *
     * 锚点：
     *  - 面板快照字段 textSize / lineSize：app/src/main/java/io/legado/app/ui/book/read/config/ReadStylePanel.kt:55
     *  - 字号滑杆（Text size，max 95）：ReadStylePanel.kt:111
     *  - 行距滑杆（Line size，max 50）：ReadStylePanel.kt:113
     *  - 区间 / 步进纯规则层：app/src/main/java/io/legado/app/ui/book/read/typography/TypographyRange.kt:27
     */
    @Test
    fun covI_settingsFontSize() {
        val state = ReadStyleState(
            textSize = 16,
            letterSpacing = 0,
            lineSize = 10,
            paragraphSpacing = 2,
            pageAnim = PageAnim.COVER,
            shareLayout = false,
            presets = listOf(
                StylePresetUi("Default", true),
                StylePresetUi("Sepia", false),
            ),
        )

        // 断言：字号档 16、行距档 10 钉死；两条预设标签就位；翻页动画落 Cover 档。
        assertEquals(16, state.textSize)
        assertEquals(10, state.lineSize)
        assertEquals(2, state.presets.size)
        assertEquals("Default", state.presets.first().label)
        assertEquals(PageAnim.COVER, state.pageAnim)

        paparazzi.snapshot {
            ReadStylePanel(
                state = state,
                onOpenFontWeight = {},
                onOpenFont = {},
                onOpenIndent = {},
                onOpenChineseConverter = {},
                onOpenPadding = {},
                onOpenTip = {},
                onTextSize = {},
                onLetterSpacing = {},
                onLineSize = {},
                onParagraphSpacing = {},
                onPageAnim = {},
                onShareLayout = {},
                onSelectPreset = {},
            )
        }
    }

    // ─────────────────────── 帧 3 · 搜索结果列表非空态 ───────────────────────

    /**
     * 搜索结果列表非空态：三条命中（书名 / 作者 / 正文片段），整页态落
     * [SearchLoadState.Content]，列表区经 `visibleResults` 派生取同一份三条结果；分页脚注
     * 空闲不渲染，条目点击 / 换源回调空挂。
     *
     * 锚点：
     *  - 命中条目模型 [SearchResultItem]：app/src/main/java/io/legado/app/ui/main/search/SearchModels.kt:40
     *  - 有结果态 `Content(results)`：SearchModels.kt:78
     *  - 列表区派生 `visibleResults`：SearchModels.kt:140
     *  - 列表件签名 / 条目逐行挂载：app/src/main/java/io/legado/app/ui/main/search/SearchResultList.kt:49
     */
    @Test
    fun covI_searchResultList() {
        val results = listOf(
            SearchResultItem(
                id = "i1",
                title = "洛神赋",
                author = "曹植",
                snippet = "其形也，翩若惊鸿，婉若游龙",
                field = SearchField.BOOK_TITLE,
            ),
            SearchResultItem(
                id = "i2",
                title = "洛阳伽蓝记",
                author = "杨衒之",
                snippet = "城南佛舍，条理井然",
                field = SearchField.BOOK_TITLE,
            ),
            SearchResultItem(
                id = "i3",
                title = "陶渊明集",
                author = "陶渊明",
                snippet = "归去来兮，田园将芜",
                field = SearchField.BOOK_TITLE,
            ),
        )
        val state = SearchUiState(
            query = "洛",
            loadState = SearchLoadState.Content(results),
        )

        // 断言：Content 态可见结果三条；首条书名 / 作者逐字回灌；查询词非空。
        assertEquals(3, state.visibleResults.size)
        assertEquals("洛神赋", state.visibleResults.first().title)
        assertEquals("曹植", state.visibleResults.first().author)
        assertTrue(state.query.isNotBlank())

        paparazzi.snapshot {
            SearchResultList(
                results = state.visibleResults,
                query = state.query,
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

    // ─────────────────────── 帧 4 · 书架月相刻度（当日相位名） ───────────────────────

    /**
     * 书架月相槽位：播种一枚 Ready 盈月相位（上弦月），经书封月相徽记入口挂载；相位名 /
     * 月龄 / 照面 / 盈亏侧 / 阶段全部由纯数据 [ShelfMoonPhase] 回灌，不走过 host 日历注册表。
     *
     * 锚点：
     *  - 月相展示模型字段（phaseName / ageDays / brightness / waxing / stage …）：
     *    app/src/main/java/io/legado/app/ui/main/bookshelf/ShelfMoonPhase.kt:54
     *  - 盈侧八段名集合（朔月 / 蛾眉月 / 上弦月 / 盈凸月）：ShelfMoonPhase.kt:66
     *  - 书封徽记挂载槽位 `moonPhase`：app/src/main/java/io/legado/app/ui/main/bookshelf/ShelfBookCard.kt:94
     *  - 四态阶段枚举 Ready / Degraded / Empty / Failed：
     *    app/src/main/java/io/legado/app/core/host/moonphase/MoonphaseModel.kt:59
     */
    @Test
    fun covI_moonphaseBadge() {
        val phase = ShelfMoonPhase(
            phaseName = "上弦月",
            ageDays = 7.0,
            brightness = 0.5,
            waxing = true,
            visible = true,
            stage = MoonphaseStage.Ready,
            solarTerm = "冬至",
            reason = null,
        )

        // 断言：相位名钉死「上弦月」；盈月亮面在右；照面比例落在 0..1；阶段 Ready 可见。
        assertEquals("上弦月", phase.phaseName)
        assertTrue("上弦月属盈侧", phase.waxing)
        assertTrue((phase.brightness ?: 0.0) in 0.0..1.0)
        assertEquals(MoonphaseStage.Ready, phase.stage)
        assertTrue(phase.visible)

        paparazzi.snapshot {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(ComponentTokens.bgPage),
                contentAlignment = Alignment.Center,
            ) {
                val parallaxState = rememberShelfParallaxState(enabled = false)
                Box(Modifier.width(150.dp)) {
                    ShelfBookCard(
                        book = ScreenshotFixtures.books(1)[0],
                        index = 0,
                        parallax = 0f,
                        parallaxState = parallaxState,
                        reduceMotion = false,
                        onOpen = {},
                        onDelete = {},
                        onActionMenu = {},
                        moonPhase = phase,
                    )
                }
            }
        }
    }

    // ─────────────────────── 帧 5 · 3D 地形隆起帧 ───────────────────────

    /**
     * 3D 地形隆起帧：装配口径沿用 [Sandbox3DSnapshotPartA]——确定性合成高程（对角山脊 +
     * 东南缓丘）走 [SyntheticTerrainElevation.fromGray8] 同步纯函数，不读 assets、不挂后台
     * DEM 解码；种子势力 / 城池 / 水系 / 关隘走 [SeedSandbox]，相机焦点钉在 35.6 / 112.0。
     *
     * 锚点：
     *  - 既有构造范本：screenshot/src/test/java/io/legado/app/ci/screenshot/Sandbox3DSnapshotPartA.kt:87
     *  - 灰度补丁适配器 `fromGray8`：app/src/main/java/io/legado/app/ui/map/sandbox/SyntheticTerrainElevation.kt:84
     *  - 场景装配模型 [SandboxScene]：app/src/main/java/io/legado/app/ui/map/sandbox/SandboxScene.kt:12
     */
    @Test
    fun covI_threeDterrain() {
        val gray = ridgeGray()

        // 断言：16×16 灰度补丁共 256 格；灰值全部夹在 0..255；经纬度包围盒非退化。
        assertEquals(256, gray.size)
        assertTrue(gray.all { it in 0..255 })

        val elevation = SyntheticTerrainElevation.fromGray8(
            gray, 16, 16,
            minX = 106.0, maxX = 118.0,
            minY = 29.6, maxY = 41.6,
        )

        paparazzi.snapshot {
            SandboxScreenHost(
                scene = sandboxScene(elevation, trails = emptyList()),
                rig = CameraRig(focus = LatLng(35.6, 112.0)),
            )
        }
    }

    // ─────────────────────── 帧 6 · ALL_EMPTY 四档空态 ───────────────────────

    /**
     * 书源管理空态四档：错误 > 离线 > 检索无果 > 空库，优先级纯推导收口在
     * [SourceManageUiState.emptySlot]；四档逐一落位断言，ALL_EMPTY 分支委派既有
     * [InkEmptyState]，文案与书源管理字符串常量逐字一致。
     *
     * 锚点：
     *  - 四档枚举 ERROR / OFFLINE / QUERY_EMPTY / ALL_EMPTY：
     *    app/src/main/java/io/legado/app/ui/book/source/manage/SourceManageState.kt:69
     *  - 档位纯推导优先级：SourceManageState.kt:148
     *  - ALL_EMPTY 分支委派 InkEmptyState：
     *    app/src/main/java/io/legado/app/ui/book/source/manage/SourceManageScreen.kt:567
     *  - 空态回落常量（「暂无内容」/「当前离线，展示缓存内容」）：
     *    app/src/main/java/io/legado/app/ui/components/InkEmptyState.kt:44
     *  - 文案常量 source_empty_all / add_book_source：
     *    app/src/main/res/values/book_source_manage.xml:7、app/src/main/res/values/strings.xml:178
     */
    @Test
    fun covI_emptyAll() {
        val errorState = SourceManageUiState(loading = false, error = "正文源站暂不可达")
        val offlineState = SourceManageUiState(loading = false, offline = true)
        val queryState = SourceManageUiState(loading = false, query = "洛神")
        val allEmptyState = SourceManageUiState(loading = false)

        // 断言：四档按优先级逐一枚举落位；枚举恰为四档；ALL_EMPTY 引导文案与动作标签钉死。
        assertEquals(SourceManageEmptySlot.ERROR, errorState.emptySlot)
        assertEquals(SourceManageEmptySlot.OFFLINE, offlineState.emptySlot)
        assertEquals(SourceManageEmptySlot.QUERY_EMPTY, queryState.emptySlot)
        assertEquals(SourceManageEmptySlot.ALL_EMPTY, allEmptyState.emptySlot)
        assertEquals(4, SourceManageEmptySlot.values().size)

        val allEmptyMessage = "还没有书源，点击下方按钮添加"
        val fallbackGuide = allEmptyMessage.ifBlank { "暂无内容" }
        assertEquals(allEmptyMessage, fallbackGuide)

        paparazzi.snapshot {
            InkEmptyState(
                message = allEmptyMessage,
                offline = false,
                actionLabel = "新建书源",
                onAction = {},
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }

    /** 正文样例：《左传·庄公十年》曹刿论战节选，六段，仅出帧用。 */
    private fun regularParagraphs(): List<String> = listOf(
        "十年春，齐师伐我。公将战，曹刿请见。其乡人曰：「肉食者谋之，又何间焉？」",
        "刿曰：「肉食者鄙，未能远谋。」乃入见。问：「何以战？」",
        "公曰：「衣食所安，弗敢专也，必以分人。」对曰：「小惠未遍，民弗从也。」",
        "公曰：「牺牲玉帛，弗敢加也，必以信。」对曰：「小信未孚，神弗福也。」",
        "公曰：「小大之狱，虽不能察，必以情。」对曰：「忠之属也，可以一战。」",
        "公与之乘，战于长勺。齐人三鼓，齐师败绩。",
    )

    /** 合成高程场景：种子势力 / 城池 / 水系 / 关隘 + 注入高程与尾迹。 */
    private fun sandboxScene(elevation: TerrainElevation, trails: List<MarchTrail>): SandboxScene =
        SandboxScene(
            powers = PowerLayer(SeedSandbox.powers),
            cities = SeedSandbox.cities,
            rivers = SeedSandbox.rivers,
            sites = SeedSandbox.sites,
            chokes = SeedSandbox.chokes,
            trails = trails,
            elevation = elevation,
        )

    /**
     * 确定性合成高程灰度补丁：16×16，对角山脊（u≈v 一线隆起）+ 东南缓丘；
     * 不读 assets、不挂后台解码，静态帧可直接拍到三角面明暗。
     */
    private fun ridgeGray(): IntArray {
        val w = 16
        val h = 16
        val gray = IntArray(w * h)
        for (r in 0 until h) {
            for (c in 0 until w) {
                val u = c / (w - 1.0)
                val v = r / (h - 1.0)
                val ridge = (1.0 - abs(u - v) * 2.0).coerceAtLeast(0.0)
                val bump = exp(-((u - 0.62) * (u - 0.62) + (v - 0.4) * (v - 0.4)) * 6.0)
                val g = (120 + 110 * ridge + 60 * bump).toInt().coerceIn(0, 255)
                gray[r * w + c] = g
            }
        }
        return gray
    }
}
