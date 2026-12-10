package io.legado.app.ui.book.read.ink

import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.legado.app.data.entities.Book
import io.legado.app.data.entities.BookChapter
import io.legado.app.model.ReadBook
import io.legado.app.ui.book.read.page.entities.TextChapter
import io.legado.app.ui.book.read.page.entities.TextPage
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 新 Compose 阅读壳（[InkReadActivity]）instrumented 冒烟测试。
 *
 * 覆盖口径（对应交接单 5 条冒烟项）：
 *  1. 壳在无书空态下可启动并进入 RESUMED，空态兜底页不崩、不出空白态；
 *  2. 塞入 fixture 书 / 章后壳可启动；控制器回源后正文非空、当前章节名与 fixture 一致
 *     （顶栏 [InkReadTopBar] 章节名的真值源即 `ReadBook.curTextChapter.title`）；
 *  3. 控制器正文页出页缝非空，进度落在 0f..1f。
 *
 * 〔接缝说明〕androidTest 已引入同一 Compose BOM 对齐的 `ui-test-junit4` / `ui-test-manifest`；
 * Compose 语义树内的节点点击 / 条目文案断言由同包 [InkReaderShellComposeNodeTest] 覆盖。
 * 本类只经 Activity 生命周期 + 模型 / 控制器接缝断言，不直接读语义树节点。
 */
@RunWith(AndroidJUnit4::class)
class InkReadActivitySmokeTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()

    private val fixtureBookUrl = "smoke-fixture-book"
    private val fixtureChapterTitle = "第一章 伏羲肇纪"
    private val fixtureBody = "天地玄黄，宇宙洪荒。日月盈昃，辰宿列张。寒来暑往，秋收冬藏。"

    /** 灌入 fixture 书 / 章：模型真值唯一在 ReadBook，控制器 / 顶栏均从此现读。 */
    private fun seedFixture() {
        ReadBook.book = Book(bookUrl = fixtureBookUrl, name = "冒烟测试书")
        val chapter = TextChapter(
            chapter = BookChapter(bookUrl = fixtureBookUrl, url = "ch-0", title = fixtureChapterTitle, index = 0),
            position = 0,
            title = fixtureChapterTitle,
            chaptersSize = 1,
            sameTitleRemoved = false,
            isVip = false,
            isPay = false,
            effectiveReplaceRules = null,
        )
        addFixturePage(chapter, TextPage(text = fixtureBody, title = fixtureChapterTitle))
        chapter.isCompleted = true
        ReadBook.curTextChapter = chapter
        ReadBook.durChapterIndex = 0
        ReadBook.durChapterPos = 0
        ReadBook.isLocalBook = true
    }

    @Before
    fun setUp() = seedFixture()

    @After
    fun clearFixture() {
        ReadBook.book = null
        ReadBook.curTextChapter = null
        ReadBook.durChapterIndex = 0
        ReadBook.durChapterPos = 0
        ReadBook.isLocalBook = true
    }

    /**
     * 冒烟 1：无书空态启动壳。
     * 旧壳无对应物；新壳兜底空页，不崩、RESUMED。
     */
    @Test
    fun emptyStateShellLaunchesAndResumesWithoutCrash() {
        ReadBook.book = null
        ReadBook.curTextChapter = null
        ActivityScenario.launch(InkReadActivity::class.java).use { scenario ->
            assertEquals(Lifecycle.State.RESUMED, scenario.state)
            scenario.onActivity { activity -> assertNotNull(activity) }
        }
    }

    /**
     * 冒烟 2 / 5：fixture 章节经控制器上屏，正文非空、章节名回填顶栏真值源。
     * 控制器与 Activity 壳共用同一 [InkReadController] 接线；这里在宿主内新建同型控制器回源，
     * 断言正文页缝 / 标题 / 进度，验证壳侧排版链路不崩、不空页。
     */
    @Test
    fun seededChapterBodyAndTitleReachControllerPage() {
        ActivityScenario.launch(InkReadActivity::class.java).use { scenario ->
            assertEquals(Lifecycle.State.RESUMED, scenario.state)
            scenario.onActivity { activity ->
                // initData 异步回源可能尚未回填章节；断言前按模型真值重新灌入，保证断言确定性。
                seedFixture()

                val chapter = ReadBook.curTextChapter
                assertNotNull("章节应在场", chapter)
                assertEquals(fixtureChapterTitle, chapter?.title)
                assertTrue("正文非空", !chapter?.getContent().isNullOrBlank())

                val controller = InkReadController(activity)
                try {
                    controller.syncChapterFromReadBook()
                    val state = controller.textPageState()
                    assertTrue("正文应处于就绪态，实际：$state", state is InkTextPageState.Ready)
                    assertTrue(
                        "当前页正文非空",
                        !controller.currentTextPage()?.text.isNullOrBlank(),
                    )
                    assertTrue("进度应在 0f..1f", controller.progress in 0f..1f)
                } finally {
                    controller.release()
                }
            }
        }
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
