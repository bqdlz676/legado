package io.legado.app.ui.main.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 搜索页四档正文壳契约验收（纯 JVM，离线可跑）。
 *
 * 〔口径〕
 * - 四档枚举 [SearchPageStage] 与归并纯函数 [resolveSearchPageStage]：六态检索态 →
 *   Ready / Loading / Empty / Error；与书架浮层七分区状态机 [ShelfSearch.bodyOf] 正交。
 * - 壳只挂载既有搜索栈构件（历史面板 / 加载点 / 结果列表 / 兜底正文 / 空态卡），不新造面板。
 * - 色值纪律：壳源码不出现裸 hex、不引 MaterialTheme、不挂 Material ripple。
 * - 兜底文案走 [SearchTokens] 单源，不在壳内写死文案副本。
 *
 * 〔字面量来源〕本文件断言引用的构件符号名 / token 字段名均逐字取自生产源
 * （`ui/main/search/SearchPageScreen.kt` 与既有构件签名）；不写死宽高副本。
 */
class SearchPageScreenContractTest {

    private val searchSourceDir = "src/main/java/io/legado/app/ui/main/search"

    private fun projectFile(pathInApp: String): File =
        listOf(File(pathInApp), File("app/$pathInApp"))
            .firstOrNull { it.isFile }
            ?: error("Missing project file: $pathInApp")

    private fun readShell(): String =
        projectFile("$searchSourceDir/SearchPageScreen.kt").readText()

    private val javaRoot: File by lazy {
        sequenceOf(File("src/main/java"), File("app/src/main/java"))
            .first { it.isDirectory }
    }

    // 1. 六态检索态 → 四档画面归并：Idle / Content 落 Ready；Loading 落 Loading；
    //    Empty 落 Empty；Error / Offline 落 Error。
    @Test
    fun `resolver maps six load states to four page stages`() {
        assertEquals(SearchPageStage.Ready, resolveSearchPageStage(SearchLoadState.Idle))
        assertEquals(
            SearchPageStage.Ready,
            resolveSearchPageStage(SearchLoadState.Content(emptyList())),
        )
        assertEquals(SearchPageStage.Loading, resolveSearchPageStage(SearchLoadState.Loading))
        assertEquals(
            SearchPageStage.Empty,
            resolveSearchPageStage(SearchLoadState.Empty("左传")),
        )
        assertEquals(
            SearchPageStage.Error,
            resolveSearchPageStage(SearchLoadState.Error("检索暂时不可用")),
        )
        assertEquals(SearchPageStage.Error, resolveSearchPageStage(SearchLoadState.Offline()))
    }

    // 2. 壳接线：书架浮层正文交给 [SearchPageBody]；旧本地兜底壳符号已退役，不再出现在宿主。
    @Test
    fun `host overlay delegates body to page shell`() {
        // 书架页已拆为同包多文件：契约回证拼读整包源文本（等价拆分前读单文件）。
        val host = File(javaRoot, "io/legado/app/ui/main/bookshelf").listFiles()
            .orEmpty()
            .filter { it.isFile && it.name.startsWith("Bookshelf") && it.name.endsWith(".kt") }
            .sortedBy { it.name }
            .joinToString("\n") { it.readText() }
        assertTrue("宿主浮层正文必须接线 SearchPageBody", host.contains("SearchPageBody("))
        assertFalse("旧本地兜底壳 OverlayFallbackWithCache 已退役", host.contains("OverlayFallbackWithCache"))
    }

    // 3. 四档正文复用既有搜索栈构件：历史/热门面板、结果列表、三点加载、兜底正文、空态卡。
    @Test
    fun `shell delegates to existing stack components`() {
        val shell = readShell()
        listOf(
            "SearchHistoryPanel(",
            "SearchResultList(",
            "SearchLoadingDots(",
            "SearchFallbackBody(",
            "EmptyStateCard(",
        ).forEach { marker ->
            assertTrue("四档正文壳未引用既有构件：$marker", shell.contains(marker))
        }
    }

    // 4. 色值 / ripple 纪律：壳源码不出现裸 hex、不引 MaterialTheme、不挂 rememberRipple。
    @Test
    fun `shell keeps token and ripple discipline`() {
        val shell = readShell()
        assertFalse("壳不得挂 Material ripple", shell.contains("rememberRipple"))
        assertFalse("壳不得引 MaterialTheme", shell.contains("MaterialTheme."))
        assertFalse(
            "壳不得出现裸 hex 色值",
            Regex("0x[0-9A-Fa-f]{6,8}").containsMatchIn(shell),
        )
    }

    // 5. 兜底文案 / 重试标签走 SearchTokens 单源，壳内不写死文案副本。
    @Test
    fun `fallback messages route through search tokens`() {
        val shell = readShell()
        assertTrue(shell.contains("SearchTokens.EMPTY_MESSAGE"))
        assertTrue(shell.contains("SearchTokens.ERROR_MESSAGE"))
        assertTrue(shell.contains("SearchTokens.OFFLINE_MESSAGE"))
        assertTrue(shell.contains("SearchTokens.RETRY_LABEL"))
    }
}
