package io.legado.app.help.artifact

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 古籍引文标点与省略号规范纯 JVM 验收（只用 org.junit + JDK，不依赖 Android / Compose / 资源）。
 *
 * 覆盖四态：Normalized（引号统一、省略号统一、破折号统一、标点折叠、空白压缩、连字符还原、
 * 改动位置与理由）；PartiallyNormalized（改动数超上界）；Unchanged（已合规范式零改动、
 * 书名号保留、夹注不动）；InsufficientData（空文本、引号不配对、括号不配对）。另含确定性。
 * W64 [QuotationProvenance]、W98 [GlyphVariantsNormalizer] 既有件只读参考，本测试不改既有文件。
 */
class QuotationNormalizerTest {

    /**
     * JUnit 4.13.2 的 [org.junit.Assert] 未提供 assertInstanceOf；本私有封装保持「类型断言 + 回传实例」
     * 语义，等价 JUnit5 `Assertions.assertInstanceOf`；调用点签名与原写法一致。
     */
    private fun <T> assertInstanceOf(expected: Class<T>, actual: Any?): T {
        org.junit.Assert.assertTrue(expected.isInstance(actual))
        @Suppress("UNCHECKED_CAST")
        return actual as T
    }

    private fun normalized(r: QuotationNormalizer.QuotationNormalizeResult) =
        r as QuotationNormalizer.QuotationNormalizeResult.Normalized

    private fun partially(r: QuotationNormalizer.QuotationNormalizeResult) =
        r as QuotationNormalizer.QuotationNormalizeResult.PartiallyNormalized

    private fun unchanged(r: QuotationNormalizer.QuotationNormalizeResult) =
        r as QuotationNormalizer.QuotationNormalizeResult.Unchanged

    private fun insufficient(r: QuotationNormalizer.QuotationNormalizeResult) =
        r as QuotationNormalizer.QuotationNormalizeResult.InsufficientData

    @Test
    fun `直角弯体引号统一为规范双引号`() {
        val result = QuotationNormalizer.normalize("「子曰」")

        val ok = normalized(result)
        assertEquals("“子曰”", ok.text)
        assertEquals(2, ok.edits.size)
        assertTrue(ok.edits.all { it.reason == QuotationNormalizer.EditReason.QUOTE_UNIFY })
    }

    @Test
    fun `书名号原样保留不被归一`() {
        val result = QuotationNormalizer.normalize("《论语·学而》有云")

        val ok = unchanged(result)
        assertEquals("《论语·学而》有云", ok.text)
        // 零改动由 sealed 分支类型守卫（产出改动会落 Normalized/PartiallyNormalized，unchanged 强转即抛 ClassCastException）；
        // reason 为源码唯一构造点写死口径句，按等值回读，不留恒真的 isNotBlank()。
        assertEquals("引号、省略号、破折号、空白与夹注边界均已合规范式，无需改动", ok.reason)
    }

    @Test
    fun `六点英文省略号统一为六点规范省略号`() {
        val result = QuotationNormalizer.normalize("他说......")

        val ok = normalized(result)
        assertEquals("他说……", ok.text)
        val edit = ok.edits.single { it.reason == QuotationNormalizer.EditReason.ELLIPSIS_UNIFY }
        assertEquals("......", edit.original)
        assertEquals("……", edit.normalized)
    }

    @Test
    fun `三点英文省略号统一为六点规范省略号`() {
        val result = QuotationNormalizer.normalize("未尽之意...")

        val ok = normalized(result)
        assertEquals("未尽之意……", ok.text)
        assertTrue(ok.edits.any { it.reason == QuotationNormalizer.EditReason.ELLIPSIS_UNIFY })
    }

    @Test
    fun `单字符省略号统一为六点规范省略号`() {
        val result = QuotationNormalizer.normalize("未尽之意…")

        val ok = normalized(result)
        assertEquals("未尽之意……", ok.text)
        val edit = ok.edits.single { it.reason == QuotationNormalizer.EditReason.ELLIPSIS_UNIFY }
        assertEquals("…", edit.original)
    }

    @Test
    fun `省略号前置句读标点折叠不再并列`() {
        val result = QuotationNormalizer.normalize("道之不行，……")

        val ok = normalized(result)
        assertEquals("道之不行……", ok.text)
        assertTrue(ok.edits.any {
            it.reason == QuotationNormalizer.EditReason.PUNCT_FOLD && it.original == "，"
        })
    }

    @Test
    fun `省略号后置句读标点折叠不再并列`() {
        val result = QuotationNormalizer.normalize("……。")

        val ok = normalized(result)
        assertEquals("……", ok.text)
        assertTrue(ok.edits.any {
            it.reason == QuotationNormalizer.EditReason.PUNCT_FOLD && it.original == "。"
        })
    }

    @Test
    fun `首尾空白与多余换行压缩`() {
        val result = QuotationNormalizer.normalize(" 　引文 \n\n")

        val ok = normalized(result)
        assertEquals("引文", ok.text)
        assertTrue(ok.edits.any { it.reason == QuotationNormalizer.EditReason.WHITESPACE_COMPRESS })
    }

    @Test
    fun `夹注括号内文字原样不动`() {
        val result = QuotationNormalizer.normalize("子曰（仲尼曰「仁」）")

        val ok = unchanged(result)
        assertEquals("子曰（仲尼曰「仁」）", ok.text)
        // 零改动由 sealed 分支类型守卫（产出改动会落 Normalized/PartiallyNormalized，unchanged 强转即抛 ClassCastException）；
        // reason 为源码唯一构造点写死口径句，按等值回读，不留恒真的 isNotBlank()。
        assertEquals("引号、省略号、破折号、空白与夹注边界均已合规范式，无需改动", ok.reason)
    }

    @Test
    fun `跨行行尾连字符随换行还原接回`() {
        val result = QuotationNormalizer.normalize("德-\n行")

        val ok = normalized(result)
        assertEquals("德行", ok.text)
        val edit = ok.edits.single { it.reason == QuotationNormalizer.EditReason.LINE_HYPHEN_JOIN }
        assertEquals("-\n", edit.original)
        assertEquals("", edit.normalized)
    }

    @Test
    fun `每处改动带原始位置与非空理由可回源`() {
        val result = QuotationNormalizer.normalize("「学而」时习之......")

        val ok = normalized(result)
        assertTrue(ok.edits.isNotEmpty())
        ok.edits.forEach { edit ->
            // 夹具原文 `「学而」时习之......` 共 13 字，位置须落在长度内。
            assertTrue("位置 ${edit.position} 应在原文长度内", edit.position in 0..13)
            assertTrue("原片段非空", edit.original.isNotEmpty())
            assertTrue("理由标签非空", edit.reason.label.isNotBlank())
        }
        val first = ok.edits.first()
        assertEquals(0, first.position)
        assertEquals("「", first.original)
    }

    @Test
    fun `en dash 破折号异体归一为单 em dash`() {
        val result = QuotationNormalizer.normalize("曷–为仁")

        val ok = normalized(result)
        assertEquals("曷—为仁", ok.text)
        assertTrue(ok.edits.any { it.reason == QuotationNormalizer.EditReason.DASH_UNIFY })
    }

    @Test
    fun `引号开合数量不等显式拒绝不补引号`() {
        val result = QuotationNormalizer.normalize("「子曰")

        assertInstanceOf(QuotationNormalizer.QuotationNormalizeResult.InsufficientData::class.java, result)
        val bad = insufficient(result)
        assertTrue(bad.reason.contains("引号"))
    }

    @Test
    fun `括号不成对显式拒绝不猜边界`() {
        val result = QuotationNormalizer.normalize("子曰（仲尼")

        assertInstanceOf(QuotationNormalizer.QuotationNormalizeResult.InsufficientData::class.java, result)
        val bad = insufficient(result)
        assertTrue(bad.reason.contains("括号"))
    }

    @Test
    fun `空串与纯空白均判数据不足`() {
        val blank = insufficient(QuotationNormalizer.normalize("   "))
        assertTrue(blank.reason.contains("空白"))

        val empty = insufficient(QuotationNormalizer.normalize(""))
        assertTrue(empty.reason.contains("空白"))
    }

    @Test
    fun `已合规范式零改动原样返回`() {
        val canonical = "子曰：“学而时习之。”"
        val result = QuotationNormalizer.normalize(canonical)

        val ok = unchanged(result)
        assertEquals(canonical, ok.text)
        // 零改动由 sealed 分支类型守卫（产出改动会落 Normalized/PartiallyNormalized，unchanged 强转即抛 ClassCastException）；
        // reason 为源码唯一构造点写死口径句，按等值回读，不留恒真的 isNotBlank()。
        assertEquals("引号、省略号、破折号、空白与夹注边界均已合规范式，无需改动", ok.reason)
    }

    @Test
    fun `归一结果两次调用确定一致`() {
        val input = "「学而」时习之......\n"
        val first = QuotationNormalizer.normalize(input)
        val second = QuotationNormalizer.normalize(input)

        assertEquals(first, second)
        assertEquals(first.hashCode(), second.hashCode())
    }

    @Test
    fun `改动处数超上界走部分归一并保留原文尾段`() {
        // 13 对角直角引号产生 26 处引号改动，超过 MAX_EDITS=24 上界。
        val input = "「仁」".repeat(13)
        val result = QuotationNormalizer.normalize(input)

        val partial = partially(result)
        assertTrue(partial.reason.contains("上界"))
        assertTrue(partial.edits.size <= QuotationNormalizer.MAX_EDITS)
        assertTrue(partial.text.isNotEmpty())
    }
}
