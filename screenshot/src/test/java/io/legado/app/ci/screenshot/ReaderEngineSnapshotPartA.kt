package io.legado.app.ci.screenshot

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * 引擎排版结果快照帧 · Part A（首页 / 中页 / 章末页）。
 *
 * 出帧口径：行、字落点、分页页序全部取自纯 JVM 排版内核 `LayoutComposer` 的合成计划，
 * 经 [ReaderEngineFixtures] 投影为纯数据模型后由 [ReaderEngineBody] 按引擎坐标贴形；
 * 不构造旧引擎 `TextPage` / `ChapterProvider` / `ContentTextView`，不起 ViewModel / Room /
 * 网络 / 路由。帧文件名由 Paparazzi 按 包名_类名_方法名 生成。
 *
 * 三帧：
 * - `engineFirstPage`：正文第一页，证明首页起排与段首缩进；
 * - `engineMiddlePage`：章节中间页，证明跨页分页正确（页界不拆字、锚点单调）；
 * - `engineChapterEndPage`：章末页，证明页尾处理与末页锚点覆盖原文末尾。
 *
 * 每帧先跑结构自检（[ReaderEngineFixtures.checkIntegrity]）：页数 ≥ 3、逐行拼接与原文一字
 * 不差、页锚点单调不回退、末页锚点覆盖末尾、内核未降级；断言不过则帧不出。
 */
class ReaderEngineSnapshotPartA {

    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.NEXUS_5)

    private val book by lazy { ReaderEngineFixtures.composeBook() }

    /** 正文第一页：首页起排 + 页眉 / 头部槽位 + 段首缩进。 */
    @Test
    fun engineFirstPage() {
        assertIntegrity()
        paparazzi.snapshot { ReaderEngineBody(book, book.pages.first()) }
    }

    /** 章节中间页：跨页分页正确，页界不掉字、锚点不回退。 */
    @Test
    fun engineMiddlePage() {
        assertIntegrity()
        val middle = book.pages[book.pages.size / 2]
        paparazzi.snapshot { ReaderEngineBody(book, middle) }
    }

    /** 章末页：页尾处理 + 末页锚点覆盖原文末尾。 */
    @Test
    fun engineChapterEndPage() {
        assertIntegrity()
        paparazzi.snapshot { ReaderEngineBody(book, book.pages.last()) }
    }

    private fun assertIntegrity() {
        val issues = ReaderEngineFixtures.checkIntegrity(book)
        assertTrue(issues.joinToString("\n"), issues.isEmpty())
        assertTrue(book.pages.size >= 3)
    }
}
