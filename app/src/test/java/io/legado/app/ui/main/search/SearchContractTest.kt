package io.legado.app.ui.main.search

import io.legado.app.ui.main.bookshelf.ShelfSearch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 搜索页契约验收（读源码文本，离线可跑）：
 * - 12 色 token 收口，hex 色值只允许出现在 SearchTokens.kt；
 * - 不引 MaterialTheme、不挂 Material ripple（rememberRipple）；
 * - 切片-13 逐字文案「搜书名、作者、或正文中的任意一句」落在 token 与输入框；
 * - 六态（Idle/Loading/Content/Empty/Error/Offline）由浮层状态机 ShelfSearch.bodyOf 分区齐全；
 * - 源文件清单齐全。
 */
class SearchContractTest {

    private val sourceDir = "src/main/java/io/legado/app/ui/main/search"

    private val sourceFiles = listOf(
        "SearchTokens.kt",
        "SearchModels.kt",
        "SearchHighlight.kt",
        "SearchMatcher.kt",
        "SearchHistory.kt",
        "SearchHotResolver.kt",
        "SearchHotBinder.kt",
        "SearchReducer.kt",
        "SearchPagingOrchestrator.kt",
        "SearchMotion.kt",
        "SearchInputBar.kt",
        "SearchResultList.kt",
        "SearchHistoryPanel.kt",
        "SearchFallback.kt",
        "SearchPageScreen.kt",
        "InkSearchViewModel.kt",
        "SearchMappers.kt",
    )

    private fun projectFile(pathInApp: String): File =
        listOf(File(pathInApp), File("app/$pathInApp"))
            .firstOrNull { it.isFile }
            ?: error("Missing project file: $pathInApp")

    private fun read(file: String): String =
        projectFile("$sourceDir/$file").readText()

    // 现役可见搜索浮层落在书架构件内（跨目录）；书架页已拆为同包多文件，按整包源文本回证。
    private fun readBookshelf(): String =
        projectFile("src/main/java/io/legado/app/ui/main/bookshelf/BookshelfScreen.kt").parentFile
            .listFiles()
            .orEmpty()
            .filter { it.isFile && it.name.startsWith("Bookshelf") && it.name.endsWith(".kt") }
            .sortedBy { it.name }
            .joinToString("\n") { it.readText() }

    @Test
    fun `all source files exist`() {
        sourceFiles.forEach { assertTrue("缺源码文件 $it", projectFile("$sourceDir/$it").isFile) }
    }

    @Test
    fun `twelve frozen color tokens are declared`() {
        val tokens = read("SearchTokens.kt")
        val colorVals = listOf(
            "BG_PAGE", "BG_SURFACE", "BG_OVERLAY",
            "TEXT_PRIMARY", "TEXT_SECONDARY", "TEXT_TERTIARY", "TEXT_ACCENT",
            "BRAND_GOLD", "BRAND_COPPER",
            "COLOR_LINK", "COLOR_DIVIDER", "COLOR_GLOW",
        )
        assertEquals(12, colorVals.size)
        colorVals.forEach { assertTrue("缺 token $it", tokens.contains("val $it")) }
    }

    @Test
    fun `hex literals live only in tokens file`() {
        sourceFiles.filterNot { it == "SearchTokens.kt" }.forEach { file ->
            val text = read(file)
            assertFalse(
                "$file 出现 hex 色值，颜色必须只取 SearchTokens",
                Regex("0x[0-9A-Fa-f]{6,8}").containsMatchIn(text),
            )
        }
    }

    @Test
    fun `no MaterialTheme import anywhere`() {
        sourceFiles.forEach { file ->
            // 契约禁止的是 MaterialTheme 的 import 与实际调用（MaterialTheme.xxx）；
            // 注释里说明“不引 MaterialTheme”的文字不算违规。
            val text = read(file)
            val leaks = text.lines().any { line ->
                val trimmed = line.trim()
                (trimmed.startsWith("import ") && trimmed.contains("MaterialTheme")) ||
                    line.contains("MaterialTheme.")
            }
            assertFalse("$file 引用了 MaterialTheme", leaks)
        }
    }

    @Test
    fun `no material ripple attachment`() {
        sourceFiles.forEach { file ->
            val text = read(file)
            assertFalse("$file 使用 rememberRipple", text.contains("rememberRipple"))
            assertFalse(
                "$file 引用 material 包",
                text.contains("androidx.compose.material."),
            )
        }
    }

    @Test
    fun `spec hint copy is verbatim in tokens and input bar`() {
        assertEquals(
            "搜书名、作者、或正文中的任意一句",
            SearchTokens.HINT_GUIDE,
        )
        assertTrue(read("SearchTokens.kt").contains(SearchTokens.HINT_GUIDE))
        assertTrue(read("SearchInputBar.kt").contains("HINT_GUIDE"))
    }

    @Test
    fun `guide line renders at 12sp in input bar`() {
        val bar = read("SearchInputBar.kt")
        assertTrue(bar.contains("12.sp"))
    }

    @Test
    fun `input bar centered narrowed width token stays in sane range and is consumed`() {
        // 切片-13 只写「居中一个输入框」无数值；比例 token 必须落在 (0,1]，
        // 360dp 典型屏宽下有效框宽 ≥ 280dp，保住一行输入与触控余量。
        assertTrue(SearchTokens.INPUT_MAX_WIDTH_RATIO > 0f)
        assertTrue(SearchTokens.INPUT_MAX_WIDTH_RATIO <= 1f)
        val typicalPhoneWidthDp = 360f
        assertTrue(typicalPhoneWidthDp * SearchTokens.INPUT_MAX_WIDTH_RATIO >= 280f)

        val tokens = read("SearchTokens.kt")
        assertTrue(tokens.contains("const val INPUT_MAX_WIDTH_RATIO: Float = 0.9f"))

        val bar = read("SearchInputBar.kt")
        assertTrue("输入框必须引用宽度上限 token", bar.contains("INPUT_MAX_WIDTH_RATIO"))
        assertTrue("输入框必须水平居中", bar.contains("CenterHorizontally"))
        // 注：Modifier 链的实际收窄 / 居中效果属 Compose 布局语义，纯 JVM 测不到，
        // 需仪器化（instrumented）测试在真机核对；本断言只钉源码引用与 token 数值区间。
    }

    @Test
    fun `visible bookshelf overlay narrows its inline field with shared width token`() {
        // 上一提交只收口快照壳 SearchInputBar；现役可见浮层是 BookshelfScreen 内联 BasicTextField，
        // 必须复用同一 [SearchTokens.INPUT_MAX_WIDTH_RATIO] 收窄并水平居中。
        // 回退为 fillMaxWidth 满宽时，文件内不再出现该 token 引用，本断言转红。
        val screen = readBookshelf()
        assertTrue("浮层输入行必须引用宽度上限 token", screen.contains("INPUT_MAX_WIDTH_RATIO"))
        assertTrue("浮层输入行必须按 token 比例收窄", screen.contains("fillMaxWidth(SearchTokens.INPUT_MAX_WIDTH_RATIO)"))
        assertTrue("浮层输入行必须水平居中", screen.contains("CenterHorizontally"))
    }

    @Test
    fun `overlay state machine maps all six search load states to bodies`() {
        // D3 收口：旧独立搜索页壳 SearchScreen.kt 已删，六态分支改由浮层状态机
        // [ShelfSearch.bodyOf] 行为锁定——构造每种整页态，断言落区，不再回证死页面源码。
        val open = ShelfSearch.open(ShelfSearch.closed)
        val states = listOf(
            SearchLoadState.Idle to ShelfSearch.OverlayBody.HISTORY_HOT,
            SearchLoadState.Loading to ShelfSearch.OverlayBody.LOADING,
            SearchLoadState.Content(emptyList()) to ShelfSearch.OverlayBody.RESULTS,
            SearchLoadState.Empty("庄子") to ShelfSearch.OverlayBody.EMPTY,
            SearchLoadState.Error("检索暂时不可用") to ShelfSearch.OverlayBody.ERROR,
            SearchLoadState.Offline() to ShelfSearch.OverlayBody.OFFLINE,
        )
        states.forEach { (loadState, expectedBody) ->
            val search = SearchUiState(loadState = loadState)
            assertEquals("$loadState 应落 $expectedBody", expectedBody, ShelfSearch.bodyOf(open, search))
        }
    }

    @Test
    fun `offline and error bodies expose retry action via overlay spec`() {
        // 重试入口由浮层分区规格表声明；兜底文案标签仍收口在 SearchTokens。
        assertTrue("失败分区必须给重试入口", ShelfSearch.specOf(ShelfSearch.OverlayBody.ERROR).hasRetryAction)
        assertTrue("离线分区必须给重试入口", ShelfSearch.specOf(ShelfSearch.OverlayBody.OFFLINE).hasRetryAction)
        assertTrue(read("SearchTokens.kt").contains(SearchTokens.RETRY_LABEL))
    }

    @Test
    fun `result list stays plain text without cover image`() {
        val list = read("SearchResultList.kt")
        assertFalse(list.contains("Image("))
        assertFalse(list.contains("AsyncImage"))
    }

    @Test
    fun `standalone search activity removed from manifest and old entry stays gone`() {
        val manifest = manifestFile().readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")
        // D25 清剿：独立搜索壳 InkSearchActivity 已从 Manifest 摘除，搜索只走书架浮层。
        assertFalse(manifest.contains(".ui.main.search.InkSearchActivity"))
        assertFalse(manifest.contains(".ui.book.search.SearchActivity"))
    }

    @Test
    fun `search package keeps shared stack without an activity shell class`() {
        // 检索编排 / 面板 / 列表构件仍被书架浮层复用；包内不再保留独立 Activity 壳。
        // 壳文件已删：这里不能用 projectFile（它在缺文件时抛异常，会把"应已删除"变成红），
        // 只用不抛的 File 存在性判定。
        val activityShell = File("$sourceDir/InkSearchActivity.kt")
        assertFalse("独立搜索壳文件应已删除", activityShell.isFile)
        val viewModel = read("InkSearchViewModel.kt")
        assertTrue(viewModel.contains("fun attach(initialKey: String?, initialScope: String?)"))
    }

    @Test
    fun `no old shell binding or adapter referenced in main sources`() {
        val mainRoot = listOf(File("src/main/java"), File("app/src/main/java"))
            .first { it.isDirectory }
        val violations = mainRoot.walkTopDown()
            .filter { it.extension == "kt" }
            .map { it.readText() }
            .filter { text ->
                text.contains("ActivityBookSearchBinding") ||
                    text.contains("HistoryKeyAdapter") ||
                    text.contains("io.legado.app.ui.book.search.SearchActivity")
            }
        assertTrue("旧搜索壳残留引用: $violations", violations.none())
    }

    @Test
    fun `query length cap token is declared`() {
        assertTrue(read("SearchTokens.kt").contains("QUERY_MAX_LEN"))
    }

    @Test
    fun `reveal easing duration and overlay token match motion contract`() {
        val tokens = read("SearchTokens.kt")
        // 曲线 / 时长回指 palette 单源：源码引用存在性守卫；遮罩 bg-overlay 收口。
        assertTrue(tokens.contains("ComponentPalette.CARD_ENTER_EASING"))
        assertTrue(tokens.contains("ComponentPalette.DURATION_PAGE"))
        assertTrue(tokens.contains("BG_OVERLAY"))
    }

    private fun manifestFile(): File =
        listOf(File("src/main/AndroidManifest.xml"), File("app/src/main/AndroidManifest.xml"))
            .firstOrNull { it.isFile } ?: error("Missing AndroidManifest.xml")
}
