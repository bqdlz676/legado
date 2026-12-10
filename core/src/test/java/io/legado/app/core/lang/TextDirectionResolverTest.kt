package io.legado.app.core.lang

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [TextDirectionResolver] 单测（纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 对账口径（逐字回源 `core/src/main/java/io/legado/app/core/lang/TextDirectionResolver.kt`
 * 与 `TextDirectionState.kt`）：拉丁 / 阿拉伯 / 希伯来 / 中日韩四类强字符定向、全中性继承、
 * 无上文落 LTR、数字标点不翻转、混排以段首强字符为准、空 / 空白 / 超长拒绝、幂等、批量序稳定、
 * RTL 段内嵌拉丁仍判 RTL 各有主路径与边界断言；每个 sealed 分支 ≥1 测、每个公开常量 ≥1 测。
 * 断言同时绑状态名与成品字段，禁 `assertTrue(true)`、禁只断 `!= null`。
 *
 * 每条用例标注「改哪一行生产代码会让它红」：生产件只读，本文件不改动它。
 */
class TextDirectionResolverTest {

    private val resolver: TextDirectionResolver get() = TextDirectionResolver

    /** 取结论 sealed 分支名：状态断言走 assertEquals，不写 `assertTrue(...) is ...`。 */
    private fun stateName(result: TextDirectionState): String = when (result) {
        is TextDirectionState.Determined -> "Determined"
        is TextDirectionState.NeutralUndetermined -> "NeutralUndetermined"
        is TextDirectionState.Rejected -> "Rejected"
    }

    private fun asDetermined(r: TextDirectionState) = r as TextDirectionState.Determined

    private fun asNeutral(r: TextDirectionState) = r as TextDirectionState.NeutralUndetermined

    private fun asRejected(r: TextDirectionState) = r as TextDirectionState.Rejected

    @Test
    fun `拉丁字母段判 LTR`() {
        // 红点：拉丁块被误归中性或判成 RTL，状态名 / 方向断言红。
        val result = resolver.resolve("Hello world")
        assertEquals("Determined", stateName(result))
        val determined = asDetermined(result)
        assertEquals(TextDirection.LTR, determined.direction)
        assertEquals(0, determined.basisIndex)
        assertFalse(determined.inherited)
    }

    @Test
    fun `阿拉伯字母段判 RTL`() {
        // 红点：阿拉伯块未入 RTL 区间，本用例落中性或 LTR，方向断言红。
        val result = resolver.resolve("مرحبا")
        assertEquals("Determined", stateName(result))
        assertEquals(TextDirection.RTL, asDetermined(result).direction)
    }

    @Test
    fun `希伯来字母段判 RTL`() {
        // 红点：希伯来块被并入 LTR 或中性，方向断言红。
        val result = resolver.resolve("שלום")
        assertEquals("Determined", stateName(result))
        assertEquals(TextDirection.RTL, asDetermined(result).direction)
    }

    @Test
    fun `中日韩汉字段判 LTR`() {
        // 红点：CJK 块未入 LTR 区间，本用例落中性，状态名断言红。
        val result = resolver.resolve("你好，世界")
        assertEquals("Determined", stateName(result))
        assertEquals(TextDirection.LTR, asDetermined(result).direction)
    }

    @Test
    fun `全中性段继承上一段 RTL 方向`() {
        // 红点：中性段忽略上文直接落 LTR，或 inherited 标反，有效方向 / 继承标记断言红。
        val result = resolver.resolve("123 ،.", previous = TextDirection.RTL)
        assertEquals("NeutralUndetermined", stateName(result))
        val neutral = asNeutral(result)
        assertEquals(TextDirection.RTL, neutral.effectiveDirection)
        assertEquals(TextDirection.RTL, neutral.previousDirection)
        assertTrue(neutral.inherited)
        assertNull(neutral.model.firstStrongIndex)
        assertEquals(0, neutral.model.strongCount)
    }

    @Test
    fun `无上文全中性段落 LTR 且 inherited 为 false`() {
        // 红点：无上文时把 inherited 标成 true，或缺省方向写成 RTL，字段断言红。
        val result = resolver.resolve("123")
        assertEquals("NeutralUndetermined", stateName(result))
        val neutral = asNeutral(result)
        assertEquals(TextDirection.LTR, neutral.effectiveDirection)
        assertNull(neutral.previousDirection)
        assertFalse(neutral.inherited)
    }

    @Test
    fun `数字与标点不改变段方向`() {
        // 红点：数字 / 标点被当成强字符翻转方向，方向断言红。
        val digitsBeforeArabic = resolver.resolve("123 مرحبا")
        assertEquals(TextDirection.RTL, asDetermined(digitsBeforeArabic).direction)

        val latinWithDigits = resolver.resolve("abc 456")
        assertEquals(TextDirection.LTR, asDetermined(latinWithDigits).direction)
    }

    @Test
    fun `混排以段首强字符为准 阿拉伯在前`() {
        // 红点：取段尾强字符或多数派方向，混排段方向断言红。
        val result = resolver.resolve("مرحبا hello")
        assertEquals("Determined", stateName(result))
        assertEquals(TextDirection.RTL, asDetermined(result).direction)
    }

    @Test
    fun `混排以段首强字符为准 拉丁在前`() {
        // 红点：混排段被段尾阿拉伯字符带成 RTL，方向断言红。
        val result = resolver.resolve("hello مرحبا")
        assertEquals("Determined", stateName(result))
        assertEquals(TextDirection.LTR, asDetermined(result).direction)
    }

    @Test
    fun `空段拒绝 原因 EMPTY`() {
        // 红点：空串被当成缺省 LTR 兜底，状态名 / 原因断言红。
        val result = resolver.resolve("")
        assertEquals("Rejected", stateName(result))
        val rejected = asRejected(result)
        assertEquals(RejectReason.EMPTY, rejected.reason)
        assertTrue(rejected.detail.contains("空串"))
    }

    @Test
    fun `纯空白段拒绝 原因 BLANK`() {
        // 红点：全空白被 trim 成空后误判合法，状态名断言红。
        val result = resolver.resolve("   \t ")
        assertEquals("Rejected", stateName(result))
        assertEquals(RejectReason.BLANK, asRejected(result).reason)
    }

    @Test
    fun `超长段拒绝 原因 OVERLONG 不截断`() {
        // 红点：超长被截断后继续扫描落定方向，状态名断言红。
        val overlong = "a".repeat(TextDirectionResolver.MAX_PARAGRAPH_LENGTH + 1)
        val result = resolver.resolve(overlong)
        assertEquals("Rejected", stateName(result))
        val rejected = asRejected(result)
        assertEquals(RejectReason.OVERLONG, rejected.reason)
        assertTrue(rejected.detail.contains("超过上限"))
    }

    @Test
    fun `同输入两次判定幂等 结论与事件一致`() {
        // 红点：裁决引入顺序 / 随机 / 全局状态，两次状态名或事件表出现差异。
        val first = resolver.resolve("مرحبا hello", previous = TextDirection.LTR)
        val second = resolver.resolve("مرحبا hello", previous = TextDirection.LTR)
        assertEquals(stateName(first), stateName(second))
        assertEquals(asDetermined(first).direction, asDetermined(second).direction)
        assertEquals(asDetermined(first).events, asDetermined(second).events)
    }

    @Test
    fun `多段批量按输入序返回 方向链稳定`() {
        // 红点：批量遍历按哈希序返回，或中性段未串联上文，方向清单断言红。
        val paragraphs = listOf("hello", "مرحبا", "123 .", "שלום", "   ", "456")
        val results = resolver.resolveAll(paragraphs)
        assertEquals(paragraphs.size, results.size)

        assertEquals(TextDirection.LTR, asDetermined(results[0]).direction)
        assertEquals(TextDirection.RTL, asDetermined(results[1]).direction)
        assertEquals(TextDirection.RTL, asNeutral(results[2]).effectiveDirection)
        assertTrue(asNeutral(results[2]).inherited)
        assertEquals(TextDirection.RTL, asDetermined(results[3]).direction)
        assertEquals(RejectReason.BLANK, asRejected(results[4]).reason)
        // 拒绝段不建立方向，末段中性仍沿更早的 RTL。
        assertEquals(TextDirection.RTL, asNeutral(results[5]).effectiveDirection)
        assertTrue(asNeutral(results[5]).inherited)
    }

    @Test
    fun `RTL 段内嵌入拉丁仍判 RTL`() {
        // 红点：段内拉丁片段把整段带成 LTR，方向断言红。
        val result = resolver.resolve("مرحبا world")
        assertEquals("Determined", stateName(result))
        assertEquals(TextDirection.RTL, asDetermined(result).direction)
    }

    @Test
    fun `段首强字符位置与强字符计数正确`() {
        // 红点：首强位置跳过前导中性字符，或强字符计数把数字标点计入，字段断言红。
        val result = resolver.resolve("  123abc")
        val determined = asDetermined(result)
        assertEquals(5, determined.basisIndex)
        assertEquals(3, determined.model.strongCount)
        assertEquals("  123abc", determined.model.text)
    }

    @Test
    fun `拒绝段不建立方向 后续中性段沿用更早方向`() {
        // 红点：拒绝段把上文清成 null，后续中性段落缺省 LTR，有效方向断言红。
        val results = resolver.resolveAll(listOf("שלום", "", "789"))
        assertEquals(TextDirection.RTL, asDetermined(results[0]).direction)
        assertEquals(RejectReason.EMPTY, asRejected(results[1]).reason)
        assertEquals(TextDirection.RTL, asNeutral(results[2]).effectiveDirection)
        assertTrue(asNeutral(results[2]).inherited)
    }

    @Test
    fun `公开常量取值与阈值关系`() {
        // 红点：段长上限被改值或改成非正数，常量断言红。
        assertEquals(4000, TextDirectionResolver.MAX_PARAGRAPH_LENGTH)
        assertTrue(TextDirectionResolver.MAX_PARAGRAPH_LENGTH > 0)
    }

    @Test
    fun `批量结果顺序不依赖哈希序 逆序输入逆序输出`() {
        // 红点：批量实现按键集哈希遍历，逆序输入无法逐位对位，状态名清单断言红。
        val forward = listOf("abc", "مرحبا", "你好")
        val backward = forward.reversed()
        val forwardNames = resolver.resolveAll(forward).map(::stateName)
        val backwardNames = resolver.resolveAll(backward).map(::stateName)
        assertEquals(forwardNames.reversed(), backwardNames)
    }

    @Test
    fun `拒绝事件末位留痕 不静默吞异常`() {
        // 红点：拒绝分支未补 Rejected 事件，或事件不在末位，事件名 / 末位断言红。
        val result = resolver.resolve("   ")
        val eventNames = asRejected(result).events.map { it::class.simpleName }
        assertTrue(eventNames.contains("Rejected"))
        assertTrue(asRejected(result).events.last() is DirectionEvent.Rejected)
    }

    @Test
    fun `中性继承事件携带上文与有效方向`() {
        // 红点：继承事件漏带上文或缺省标记，事件字段断言红。
        val result = resolver.resolve("...", previous = TextDirection.RTL)
        val event = asNeutral(result).events.last() as DirectionEvent.Inherited
        assertEquals(TextDirection.RTL, event.previous)
        assertEquals(TextDirection.RTL, event.effective)
        assertTrue(event.inherited)
    }

    @Test
    fun `无上文中性继承事件标 inherited 为 false`() {
        // 红点：缺省兜底事件把 inherited 标成 true，事件字段断言红。
        val result = resolver.resolve("...")
        val event = asNeutral(result).events.last() as DirectionEvent.Inherited
        assertNull(event.previous)
        assertEquals(TextDirection.LTR, event.effective)
        assertFalse(event.inherited)
    }
}
