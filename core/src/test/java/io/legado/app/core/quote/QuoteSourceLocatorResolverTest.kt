package io.legado.app.core.quote

import io.legado.app.core.quote.LocatorReason.LOCATOR_TOO_LONG
import io.legado.app.core.quote.LocatorReason.MISSING_SOURCE
import io.legado.app.core.quote.LocatorResult.Rejected
import io.legado.app.core.quote.LocatorResult.Resolved
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [QuoteSourceLocatorResolver] 出处定位解析单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：书名优先取《》内文本，无书名号取卷 / 回章标记之外的首部片段；
 * 卷次、回章序号、章题逐项抽取；缺字段进缺失清单，书名空白 / 超长走封闭拒绝；同输入确定性。
 * 每条用例标注「改坏哪条生产规则会让它红」。
 */
class QuoteSourceLocatorResolverTest {

    private fun resolve(raw: String): LocatorResult = QuoteSourceLocatorResolver.resolve(raw)

    @Test
    fun `书名号书名卷次回章章题全解析`() {
        // 红点：任一字段抽取错位，或缺失清单误报已有字段。
        val result = resolve("《史记·项羽本纪》卷七·第十二回 鸿门宴") as Resolved
        assertEquals("史记·项羽本纪", result.locator.bookTitle)
        assertEquals("卷七", result.locator.volume)
        assertEquals("第十二回", result.locator.chapterLabel)
        assertEquals("鸿门宴", result.locator.chapterTitle)
        assertTrue(result.missingFields.isEmpty())
    }

    @Test
    fun `无书名号白话本书名加回章`() {
        // 红点：无书名号时首部片段未回落为书名，或回章序号漏识别。
        val result = resolve("三国演义 第三十二回") as Resolved
        assertEquals("三国演义", result.locator.bookTitle)
        assertEquals("第三十二回", result.locator.chapterLabel)
        assertTrue(result.missingFields.contains(LocatorField.VOLUME))
        assertTrue(result.missingFields.contains(LocatorField.CHAPTER_TITLE))
    }

    @Test
    fun `仅书名时三项定位字段记入缺失清单`() {
        // 红点：缺字段未进清单，或把书名误记为缺失。
        val result = resolve("红楼梦") as Resolved
        assertEquals("红楼梦", result.locator.bookTitle)
        assertEquals(listOf(LocatorField.VOLUME, LocatorField.CHAPTER, LocatorField.CHAPTER_TITLE), result.missingFields)
    }

    @Test
    fun `卷上次序标识单独识别`() {
        // 红点：卷上 / 卷下这类非数字卷次漏抓。
        val result = resolve("《庄子》卷上") as Resolved
        assertEquals("庄子", result.locator.bookTitle)
        assertEquals("卷上", result.locator.volume)
    }

    @Test
    fun `有卷次无回章时章题留空记入缺失`() {
        // 红点：无回章序号时，卷次后的片段被误拆成章题。
        val result = resolve("《水经注》卷三 三峡") as Resolved
        assertEquals("水经注", result.locator.bookTitle)
        assertEquals("卷三", result.locator.volume)
        assertEquals("", result.locator.chapterTitle)
        assertTrue(result.missingFields.contains(LocatorField.CHAPTER_TITLE))
    }

    @Test
    fun `空白串拒绝缺出处`() {
        // 红点：空白串被解析成空书名或空结构。
        val result = resolve("   ") as Rejected
        assertEquals(MISSING_SOURCE, result.reasonCode)
    }

    @Test
    fun `空串拒绝缺出处`() {
        val result = resolve("") as Rejected
        assertEquals(MISSING_SOURCE, result.reasonCode)
    }

    @Test
    fun `出处串超长拒绝不裁剪`() {
        // 红点：超长串被软截断落解析态，而不是整段拒绝。
        val raw = "《书》" + "·字".repeat(MAX_LOCATOR_LENGTH)
        val result = resolve(raw) as Rejected
        assertEquals(LOCATOR_TOO_LONG, result.reasonCode)
    }

    @Test
    fun `只有卷次回章无书名拒绝缺出处`() {
        // 红点：无书名时静默出空书名解析态。
        val result = resolve("卷七·第十二回") as Rejected
        assertEquals(MISSING_SOURCE, result.reasonCode)
    }

    @Test
    fun `书名号内为空视同缺出处`() {
        val result = resolve("《》第十二回") as Rejected
        assertEquals(MISSING_SOURCE, result.reasonCode)
    }

    @Test
    fun `第三章序号识别为回章字段`() {
        // 红点：章 / 节 / 折尾缀漏抓，或序号被拆进书名。
        val result = resolve("《荀子》第三章 劝学") as Resolved
        assertEquals("第三章", result.locator.chapterLabel)
        assertEquals("劝学", result.locator.chapterTitle)
    }

    @Test
    fun `有回章序号无章题时章题缺失记入清单`() {
        val result = resolve("《诗经》第一回") as Resolved
        assertEquals("第一回", result.locator.chapterLabel)
        assertEquals("", result.locator.chapterTitle)
        assertTrue(result.missingFields.contains(LocatorField.VOLUME))
        assertTrue(result.missingFields.contains(LocatorField.CHAPTER_TITLE))
    }

    @Test
    fun `同输入两次解析结果一致`() {
        // 红点：解析依赖哈希序或可变全局态，两次结论不一致。
        val first = resolve("《史记》卷一·第一回 开端")
        val second = resolve("《史记》卷一·第一回 开端")
        assertEquals(first, second)
    }
}
