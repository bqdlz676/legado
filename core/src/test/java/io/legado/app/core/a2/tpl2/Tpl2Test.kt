package io.legado.app.core.a2.tpl2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * tpl2 三件（TplKernel2 / Name2 / Tpl2Stats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：`${name}` 单次替换；缺值走兜底串；插入值不回扫；
 * 超长名截断记 CLAMPED；未闭合 / 空名 / 嵌套占位记 INVALID；统计分项对账。
 */
class Tpl2Test {

    /** 正常：单占位命中变量，成品串落位，PLAIN。 */
    @Test
    fun plainSingleSlot() {
        val result = TplKernel2.render("你好，${name}！", mapOf("name" to "李白"))
        assertEquals("你好，李白！", result.output)
        assertEquals(1, result.slots.size)
        assertEquals(1, result.replacedCount)
        assertEquals(Tpl2Mark2.PLAIN, result.mark)
    }

    /** 正常：两个占位分别命中，按模板序拼接。 */
    @Test
    fun twoSlots() {
        val result = TplKernel2.render("${a}-${b}", mapOf("a" to "1", "b" to "2"))
        assertEquals("1-2", result.output)
        assertEquals(2, result.replacedCount)
    }

    /** 推定：变量缺省，按兜底串落位，记 ASSUMED。 */
    @Test
    fun missingSlotUsesFallback() {
        val result = TplKernel2.render("${x}", emptyMap(), fallback = "缺")
        assertEquals("缺", result.output)
        assertEquals(1, result.missingCount)
        assertEquals(Tpl2Mark2.ASSUMED, result.mark)
    }

    /** 推定：缺省且兜底串为空，成品串对应位置落空。 */
    @Test
    fun missingSlotEmptyFallback() {
        val result = TplKernel2.render("[${x}]", emptyMap())
        assertEquals("[]", result.output)
        assertEquals(1, result.missingCount)
    }

    /** 正常：裸 `$` 后不接 `{`，不识别为占位，原文保留。 */
    @Test
    fun literalDollarNotSlot() {
        val result = TplKernel2.render("价格 $5 元", emptyMap())
        assertEquals("价格 $5 元", result.output)
        assertEquals(0, result.slots.size)
        assertEquals(Tpl2Mark2.PLAIN, result.mark)
    }

    /** 单次收口：变量值里即便含占位形态，也不再回扫出第二个占位。 */
    @Test
    fun slotValueNotRescanned() {
        val result = TplKernel2.render("${t}", mapOf("t" to "${evil}"))
        assertEquals("${evil}", result.output)
        assertEquals(1, result.slots.size)
        assertEquals(1, result.replacedCount)
        assertTrue(result.slots[0].resolved)
    }

    /** 正常：占位名含下划线与连字符，合法命中。 */
    @Test
    fun placeholderNameUnderscoreDash() {
        val result = TplKernel2.render("${user-name}", mapOf("user-name" to "ok"))
        assertEquals("ok", result.output)
        assertEquals(Tpl2Mark2.PLAIN, result.mark)
    }

    /** 正常：同一占位重复出现，各自替换一次。 */
    @Test
    fun repeatedSlotReplacedEach() {
        val result = TplKernel2.render("${x}${x}", mapOf("x" to "7"))
        assertEquals("77", result.output)
        assertEquals(2, result.replacedCount)
    }

    /** 边界：空模板直出，无占位，PLAIN。 */
    @Test
    fun emptyTemplatePlain() {
        val result = TplKernel2.render("", emptyMap())
        assertEquals("", result.output)
        assertEquals(0, result.slots.size)
        assertEquals(Tpl2Mark2.PLAIN, result.mark)
    }

    /** 钳制：占位名超长截断到上限，槽位与回执记 CLAMPED。 */
    @Test
    fun longNameClamped() {
        val long = "a".repeat(33)
        val vars = mapOf(Name2.clampName(long) to "v")
        val result = TplKernel2.render("\${$long}", vars)
        assertEquals("v", result.output)
        assertEquals(Tpl2Mark2.CLAMPED, result.slots[0].mark)
        assertEquals(Tpl2Mark2.CLAMPED, result.mark)
    }

    /** 单次收口：兜底串里即便含占位形态，也不回扫出额外占位。 */
    @Test
    fun fallbackDoesNotRescan() {
        val result = TplKernel2.render("[${x}]", emptyMap(), fallback = "回 ${x} 退")
        assertEquals("回 ${x} 退", result.output)
        assertEquals(1, result.slots.size)
        assertEquals(1, result.missingCount)
    }

    /** 非法：`${` 到模板尾未闭合，原始片段保留，记 INVALID。 */
    @Test
    fun unterminatedPlaceholderInvalid() {
        val result = TplKernel2.render("${name", emptyMap())
        assertEquals("${name", result.output)
        assertEquals(1, result.illegalCount)
        assertEquals(Tpl2Mark2.INVALID, result.mark)
    }

    /** 非法：空占位名 `${}`，记 INVALID，原文保留。 */
    @Test
    fun emptyNameInvalid() {
        val result = TplKernel2.render("${}", emptyMap())
        assertEquals("${}", result.output)
        assertEquals(1, result.illegalCount)
        assertEquals(Tpl2Mark2.INVALID, result.mark)
    }

    /** 非法：占位内部再嵌 `${...}`，记嵌套非法，原文保留。 */
    @Test
    fun nestedPlaceholderInvalid() {
        val result = TplKernel2.render("${a${b}}", emptyMap())
        assertEquals("${a${b}}", result.output)
        assertEquals(1, result.illegalCount)
        assertEquals(Tpl2Mark2.INVALID, result.mark)
    }

    /** 计数：累加器对账占位 / 命中 / 缺省 / 非法与三态分桶；Empty 全零。 */
    @Test
    fun recorderSnapshotCountersAndEmptyBaseline() {
        val result = TplKernel2.render("${a}-${b}-${x}", mapOf("a" to "1", "b" to "2"), fallback = "?")
        val recorder = Tpl2Stats2Recorder()
        recorder.recordResult(result)
        val stats = recorder.snapshot()
        assertEquals(1, stats.rounds)
        assertEquals(3, stats.slotCount)
        assertEquals(2, stats.replacedCount)
        assertEquals(1, stats.missingCount)
        assertEquals(0, stats.illegalCount)
        assertEquals(0, stats.invalidCount)
        assertEquals(Tpl2Stats2.Empty, Tpl2Stats2.snapshot(0, 0, 0, 0, 0, 0, 0, 0))
    }
}
