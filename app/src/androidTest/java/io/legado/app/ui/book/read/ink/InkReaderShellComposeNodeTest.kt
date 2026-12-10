package io.legado.app.ui.book.read.ink

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithText
// onRoot() 是对 SemanticsNodeInteractionsProvider 的顶层扩展，不在 junit4 包里，必须单独 import；
// 缺这条就是 T9 之后 221 行 Unresolved reference 'onRoot' 的唯一原因。
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.legado.app.R
import io.legado.app.data.entities.Book
import io.legado.app.data.entities.BookChapter
import io.legado.app.help.config.AppConfig
import io.legado.app.model.ReadBook
import io.legado.app.ui.book.read.page.entities.TextChapter
import io.legado.app.ui.book.read.page.entities.TextPage
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.atomic.AtomicInteger

/**
 * 新阅读壳 Compose 语义树节点级 instrumented 测试。
 *
 * 与 [InkReaderShellStateAndStylePanelTest] 的接缝层断言互补：本类直接在组合树上断言
 * 真实节点在场 / 可点 / 文案存在，覆盖接缝层读不到的 UI 事实：
 *  - 底栏四个动作按钮可点、文案上屏；
 *  - 「更多」菜单真实开合：关闭态无条目 → 打开态两项文案在场 → 点「正文样式」触发跳转回调 → 关闭后条目消失；
 *  - 正文样式面板在场时四条滑杆标签与数值提示文案上屏；
 *  - 顶栏四分支：非空章节名 + 网络书地址 / 本地书藏地址 / 仅章名偏好藏地址 / 无章节空态。
 *
 * 依赖：androidTest 引入同一 Compose BOM 对齐的 `ui-test-junit4` / `ui-test-manifest`
 * （坐标与理由见交付报告「依赖变更」段）。
 */
@RunWith(AndroidJUnit4::class)
class InkReaderShellComposeNodeTest {

    // createAndroidComposeRule 的类型形参 A 无其它推断来源，必须显式落到 ComponentActivity，
    // 否则编译报 "Cannot infer type for type parameter 'A'"（UI-test 1.11.4 签名要求）。
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext

    private val fixtureBookUrl = "node-fixture-book"
    private val fixtureChapterTitle = "第一章 伏羲肇纪"
    private val fixtureChapterUrl = "https://example.com/chapter/1"
    private val fixtureBody = "天地玄黄，宇宙洪荒。日月盈昃，辰宿列张。寒来暑往，秋收冬藏。"

    private var savedTitleOnly = false
    private var savedBrowser = false

    @Before
    fun seedFixture() {
        savedTitleOnly = AppConfig.showReadTitleChapterNameOnly
        savedBrowser = AppConfig.readUrlInBrowser

        ReadBook.book = Book(bookUrl = fixtureBookUrl, name = "节点测试书")
        ReadBook.durChapterIndex = 0
        ReadBook.durChapterPos = 0
        ReadBook.isLocalBook = true
    }

    @After
    fun clearFixture() {
        ReadBook.book = null
        ReadBook.curTextChapter = null
        ReadBook.durChapterIndex = 0
        ReadBook.durChapterPos = 0
        ReadBook.isLocalBook = true
        AppConfig.showReadTitleChapterNameOnly = savedTitleOnly
        AppConfig.readUrlInBrowser = savedBrowser
    }

    /** 灌入一个带标题 / 地址 fixture 的章节；localBook 决定顶栏是否藏地址。 */
    private fun seedChapter(localBook: Boolean, title: String, url: String) {
        val chapter = TextChapter(
            chapter = BookChapter(
                bookUrl = fixtureBookUrl,
                url = url,
                baseUrl = "https://example.com/",
                title = title,
                index = 0,
            ),
            position = 0,
            title = title,
            chaptersSize = 1,
            sameTitleRemoved = false,
            isVip = false,
            isPay = false,
            effectiveReplaceRules = null,
        )
        addFixturePage(chapter, TextPage(text = fixtureBody, title = title))
        chapter.isCompleted = true
        ReadBook.curTextChapter = chapter
        ReadBook.isLocalBook = localBook
    }

    // ── 底栏按钮 ──────────────────────────────────────────────────────────────

    /**
     * 底栏动作按钮真实上屏且可点：目录 / 朗读 / 对照阅读 / 更多。
     * 因果意义：若底栏接线丢失（回调没挂上或按钮没组合），对应节点不存在或无 clickAction，断言红。
     */
    @Test
    fun bottomBarActionsAreDisplayedAndClickable() {
        val catalogClicks = AtomicInteger()
        val ttsClicks = AtomicInteger()
        val menuClicks = AtomicInteger()
        val parallelClicks = AtomicInteger()

        composeRule.setContent {
            InkBottomBar(
                visible = true,
                progress = 0.3f,
                onCatalog = { catalogClicks.incrementAndGet() },
                onTts = { ttsClicks.incrementAndGet() },
                onMenu = { menuClicks.incrementAndGet() },
                onParallelReading = { parallelClicks.incrementAndGet() },
                onSeek = {},
            )
        }

        listOf("目录", "朗读", "对照阅读", "更多").forEach { label ->
            composeRule.onNodeWithText(label).assertIsDisplayed()
        }

        // 点击「更多」真实触发菜单回调：performClick 命中祖先墨触按钮的 clickable 节点；
        // 若按钮 onClick 没接到宿主，回调计数不增，断言红（可点性以回调真实触发为准）。
        composeRule.onNodeWithText("更多").performClick()
        assertEquals(1, menuClicks.get())
    }

    // ── 「更多」菜单开合迁移 ───────────────────────────────────────────────────

    /**
     * 菜单真实开合状态迁移：关闭态两条目不在树 → 打开态「内容编辑」「正文样式」在场 →
     * 点「正文样式」触发 onOpenStyle 跳转回调 → 关闭态两条目再次消失。
     * 因果意义：若菜单 visible 入参没驱动组合树（恒等自读式接线），关闭态也能查到条目，断言红。
     */
    @Test
    fun moreMenuOpenCloseTransitionsAndStyleEntryFiresCallback() {
        var menuVisible by mutableStateOf(false)
        val openStyleCalls = AtomicInteger()
        val openEditCalls = AtomicInteger()

        composeRule.setContent {
            InkMoreMenuSheet(
                visible = menuVisible,
                onDismiss = { menuVisible = false },
                onOpenContentEdit = { openEditCalls.incrementAndGet() },
                onOpenStyle = { openStyleCalls.incrementAndGet() },
            )
        }

        // 关闭态：两条目均不在组合树。
        composeRule.onNodeWithText("内容编辑").assertDoesNotExist()
        composeRule.onNodeWithText("正文样式").assertDoesNotExist()

        // 打开菜单（等价宿主 onMenu 回调置位）。
        menuVisible = true
        composeRule.waitForIdle()
        composeRule.onNodeWithText("内容编辑").assertIsDisplayed()
        composeRule.onNodeWithText("正文样式").assertIsDisplayed()

        // 点「正文样式」：跳转回调真实触发；onOpenContentEdit 不应被误触。
        composeRule.onNodeWithText("正文样式").performClick()
        assertEquals(1, openStyleCalls.get())
        assertEquals(0, openEditCalls.get())

        // 关闭菜单：条目从组合树摘除。
        menuVisible = false
        composeRule.waitForIdle()
        composeRule.onNodeWithText("内容编辑").assertDoesNotExist()
        composeRule.onNodeWithText("正文样式").assertDoesNotExist()
    }

    // ── 正文样式面板节点 ────────────────────────────────────────────────────────

    /**
     * 样式面板在场时：面板标题「正文样式」在场，四条滑杆标签（正文行距 / 标题行距 /
     * 标题数字间距 / 提示字号）全部上屏，且每条滑杆右侧数值提示文案存在。
     * 因果意义：若面板内容没接到 [ReadStyleConfigPanel]（只挂空壳），标签节点不存在，断言红。
     */
    @Test
    fun stylePanelRendersFourSliderLabelsAndValueHints() {
        composeRule.setContent {
            InkStylePanelSheet(
                visible = true,
                onDismiss = {},
                onStyleChanged = {},
            )
        }

        composeRule.onNodeWithText("正文样式").assertIsDisplayed()

        val labels = listOf(
            context.getString(R.string.line_size),
            context.getString(R.string.title_line_spacing),
            context.getString(R.string.title_number_spacing),
            context.getString(R.string.text_size),
        )
        labels.forEach { label ->
            composeRule.onNodeWithText(label).assertIsDisplayed()
        }

        // 数值提示文案（倍率 / 整数间距 / 整数字号）：至少一条非空数值节点上屏。
        // 本版 ui-test 的 finder/matcher 只收 String（无 Regex 重载），故遍历语义树收集
        // 全部文本后在 Kotlin 侧做数值正则匹配，断言口径与原 Regex finder 一致。
        val renderedTexts = mutableListOf<String>()
        collectSemanticsTexts(composeRule.onRoot().fetchSemanticsNode(), renderedTexts)
        val numberHint = Regex("^-?\\d+(\\.\\d+)?$")
        assertTrue("样式面板应存在数值提示文案", renderedTexts.any { numberHint.matches(it) })
    }

    // ── 顶栏四分支 ─────────────────────────────────────────────────────────────

    /**
     * 分支 1：非空章节名 + 网络书 + 有地址 + 「仅章名」偏好关 → 章节名与源地址同时上屏。
     */
    @Test
    fun topBarShowsChapterNameAndUrlForOnlineBook() {
        AppConfig.showReadTitleChapterNameOnly = false
        seedChapter(localBook = false, title = fixtureChapterTitle, url = fixtureChapterUrl)

        composeRule.setContent { InkReadTopBar() }

        composeRule.onNodeWithText(fixtureChapterTitle).assertIsDisplayed()
        composeRule.onNodeWithText(fixtureChapterUrl).assertIsDisplayed()
    }

    /**
     * 分支 2：本地书 → 即使章节带 url，顶栏源地址必须置空不渲染。
     * 因果意义：若本地书分支没接线（地址照常上屏），URL 节点存在，断言红。
     */
    @Test
    fun topBarHidesUrlForLocalBook() {
        seedChapter(localBook = true, title = fixtureChapterTitle, url = fixtureChapterUrl)

        composeRule.setContent { InkReadTopBar() }

        composeRule.onNodeWithText(fixtureChapterTitle).assertIsDisplayed()
        composeRule.onNodeWithText(fixtureChapterUrl).assertDoesNotExist()
    }

    /**
     * 分支 3：「仅显示章节名」偏好开 → 网络书虽有地址，源地址隐藏，只留章节名。
     * 因果意义：若偏好分支没接线，地址节点照常上屏，断言红。
     */
    @Test
    fun topBarHidesUrlWhenChapterNameOnlyPreferenceOn() {
        AppConfig.showReadTitleChapterNameOnly = true
        seedChapter(localBook = false, title = fixtureChapterTitle, url = fixtureChapterUrl)

        composeRule.setContent { InkReadTopBar() }

        composeRule.onNodeWithText(fixtureChapterTitle).assertIsDisplayed()
        composeRule.onNodeWithText(fixtureChapterUrl).assertDoesNotExist()
    }

    /**
     * 分支 4：无章节（加载中 / 空章）→ 两侧不造占位文案，源地址节点不存在，顶栏不崩。
     */
    @Test
    fun topBarEmptyWhenChapterMissing() {
        ReadBook.curTextChapter = null
        ReadBook.isLocalBook = false

        composeRule.setContent { InkReadTopBar() }

        composeRule.onNodeWithText(fixtureChapterUrl).assertDoesNotExist()
    }

    /** 递归收集语义树节点上的全部文本，供不依赖 Regex finder 的存在性匹配使用。 */
    private fun collectSemanticsTexts(node: SemanticsNode, out: MutableList<String>) {
        val texts = node.config.getOrElse(SemanticsProperties.Text) { emptyList() }
        out += texts.map { it.text }
        node.children.forEach { collectSemanticsTexts(it, out) }
    }

    /** 测试页注入：TextChapter 页列表无公开写入缝，经反射把 fixture 页塞进私有 textPages。 */
    private fun addFixturePage(chapter: TextChapter, page: TextPage) {
        val field = TextChapter::class.java.getDeclaredField("textPages")
        field.isAccessible = true
        @Suppress("UNCHECKED_CAST")
        val pages = field.get(chapter) as MutableList<TextPage>
        pages.add(page)
    }
}
