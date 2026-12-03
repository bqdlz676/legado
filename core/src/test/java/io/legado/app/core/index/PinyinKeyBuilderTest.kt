package io.legado.app.core.index

import io.legado.app.core.index.PinyinKeyState.FallbackReason
import io.legado.app.core.index.PinyinKeyState.PinyinKeyEvent
import io.legado.app.core.index.PinyinKeyState.PinyinKeyResult
import io.legado.app.core.index.PinyinKeyState.RejectReason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [PinyinKeyBuilder] 拼音全拼排序键纯函数单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：单字 / 双字 / 三字全拼命中、分隔符插入、全未命中回退、部分未命中
 * 仍生成且未命中槽位留原字、词条空拒绝、词条超长拒绝、音节超上限拒绝、转写表空拒绝、表键非单字符
 * 拒绝、幂等、比较序两组、键超长回退、大样本抽样确定性、确定序与输入序无关、恰为音节上限通过、
 * 事件留痕、命中占少数回退、音节归一折叠、表值空白按未命中。
 */
class PinyinKeyBuilderTest {

    private val table: Map<String, String> = mapOf(
        "张" to "zhang",
        "三" to "san",
        "李" to "li",
        "四" to "si",
        "王" to "wang",
        "五" to "wu",
        "刘" to "liu",
        "丰" to "feng",
    )

    private fun build(entry: String, dict: Map<String, String> = table) =
        PinyinKeyBuilder.build(entry, dict)

    private fun generatedOf(result: PinyinKeyResult) = when (result) {
        is PinyinKeyResult.Generated -> result
        else -> error("预期 Generated，实际 $result")
    }

    private fun fallbackOf(result: PinyinKeyResult) = when (result) {
        is PinyinKeyResult.Fallback -> result
        else -> error("预期 Fallback，实际 $result")
    }

    private fun rejectedOf(result: PinyinKeyResult) = when (result) {
        is PinyinKeyResult.Rejected -> result
        else -> error("预期 Rejected，实际 $result")
    }

    @Test
    fun `单字命中_生成全拼键音节数为一且未标回退`() {
        val result = generatedOf(build("张"))
        assertEquals("zhang", result.keyModel.key)
        assertEquals(1, result.keyModel.syllableCount)
        assertFalse(result.keyModel.fallback)
    }

    @Test
    fun `双字命中_两音节以固定分隔符连接`() {
        val result = generatedOf(build("张三"))
        assertEquals("zhang-san", result.keyModel.key)
        assertEquals(2, result.keyModel.syllableCount)
    }

    @Test
    fun `三字命中_三音节按词条顺序连接`() {
        val result = generatedOf(build("张三丰"))
        assertEquals("zhang-san-feng", result.keyModel.key)
        assertEquals(3, result.keyModel.syllableCount)
    }

    @Test
    fun `音节分隔符_键内分隔符个数恰为音节数减一`() {
        val result = generatedOf(build("李四"))
        assertEquals("li-si", result.keyModel.key)
        assertEquals(1, result.keyModel.key.count { it == '-' })
    }

    @Test
    fun `全未命中_退回原字键并留回退原因`() {
        val result = fallbackOf(build("甲乙"))
        assertEquals(FallbackReason.MISSING_TRANSLITERATION, result.reason)
        assertEquals("甲乙", result.rawKey)
        assertTrue(result.events.any { it is PinyinKeyEvent.TransliterationMiss })
    }

    @Test
    fun `部分未命中仍生成_多数命中未命中槽位保留原字`() {
        val result = generatedOf(build("张三甲"))
        assertEquals("zhang-san-甲", result.keyModel.key)
        assertEquals(3, result.keyModel.syllableCount)
        assertTrue(result.keyModel.fallback)
    }

    @Test
    fun `词条为空_拒绝EMPTY_ENTRY`() {
        val result = rejectedOf(build("   "))
        assertEquals(RejectReason.EMPTY_ENTRY, result.reason)
        assertTrue(result.events.any { it is PinyinKeyEvent.EntryBlank })
        assertFalse(result.message.isBlank())
    }

    @Test
    fun `词条超长_拒绝ENTRY_TOO_LONG`() {
        val longEntry = "张".repeat(PinyinKeyState.MAX_ENTRY_LENGTH + 1)
        val result = rejectedOf(build(longEntry))
        assertEquals(RejectReason.ENTRY_TOO_LONG, result.reason)
    }

    @Test
    fun `音节数超上限_拒绝OVER_SYLLABLE_LIMIT`() {
        val overEntry = "张".repeat(PinyinKeyState.MAX_SYLLABLES + 1)
        val result = rejectedOf(build(overEntry))
        assertEquals(RejectReason.OVER_SYLLABLE_LIMIT, result.reason)
    }

    @Test
    fun `转写表为空_拒绝EMPTY_TABLE`() {
        val result = rejectedOf(build("张", emptyMap()))
        assertEquals(RejectReason.EMPTY_TABLE, result.reason)
        assertTrue(result.events.any { it is PinyinKeyEvent.TableEmpty })
    }

    @Test
    fun `表键非单字符_拒绝NON_SINGLE_CHAR_KEY`() {
        val badTable = mapOf("张三" to "zhangsan")
        val result = rejectedOf(build("张", badTable))
        assertEquals(RejectReason.NON_SINGLE_CHAR_KEY, result.reason)
    }

    @Test
    fun `同一词条_两次调用幂等逐字段一致`() {
        val first = build("张三丰").toString()
        val second = build("张三丰").toString()
        assertEquals(first, second)
    }

    @Test
    fun `比较序_全拼按键字典序升序`() {
        val li = build("李")
        val zhang = build("张")
        assertTrue(PinyinKeyBuilder.compare(li, zhang) < 0)
        assertTrue(PinyinKeyBuilder.compare(zhang, li) > 0)
        assertEquals(0, PinyinKeyBuilder.compare(li, build("李")))
    }

    @Test
    fun `比较序_已回退条目按原字键字典序比较`() {
        val first = fallbackOf(build("乙甲"))
        val second = fallbackOf(build("甲乙"))
        assertEquals(first.rawKey.compareTo(second.rawKey), PinyinKeyBuilder.compare(first, second))
        assertEquals(0, PinyinKeyBuilder.compare(first, fallbackOf(build("乙甲"))))
    }

    @Test
    fun `键长超上限_退回原字键KEY_TOO_LONG不截断`() {
        val longSyllable = "a".repeat(PinyinKeyState.MAX_KEY_LENGTH + 1)
        val longTable = mapOf("张" to longSyllable)
        val result = fallbackOf(build("张", longTable))
        assertEquals(FallbackReason.KEY_TOO_LONG, result.reason)
        assertEquals("张", result.rawKey)
        assertTrue(result.events.any { it is PinyinKeyEvent.KeyTooLong })
    }

    @Test
    fun `大样本抽样_两次调用确定性一致`() {
        val entries = (0 until 50).map { index ->
            val char = table.keys.toList()[index % table.size]
            "$char$char"
        }
        val first = entries.map { build(it).toString() }
        val second = entries.map { build(it).toString() }
        assertEquals(first, second)
    }

    @Test
    fun `确定序_词条列表反转输入输出结果逐位一致`() {
        val entries = listOf("张三", "李四", "王五", "刘丰")
        val forward = entries.map { build(it).toString() }
        val reversed = entries.reversed().map { build(it).toString() }
        assertEquals(forward, reversed.reversed())
    }

    @Test
    fun `恰为音节上限_通过校验已生成`() {
        val atLimit = "张".repeat(PinyinKeyState.MAX_SYLLABLES)
        val result = generatedOf(build(atLimit))
        assertEquals(PinyinKeyState.MAX_SYLLABLES, result.keyModel.syllableCount)
    }

    @Test
    fun `拒绝态说明与事件留痕_不静默丢弃`() {
        val result = rejectedOf(build("张", emptyMap()))
        assertEquals(RejectReason.EMPTY_TABLE, result.reason)
        assertFalse(result.message.isBlank())
        assertTrue(result.events.isNotEmpty())
    }

    @Test
    fun `命中占少数_退回原字键不拼半截键`() {
        val result = fallbackOf(build("张甲"))
        assertEquals(FallbackReason.MISSING_TRANSLITERATION, result.reason)
        assertEquals("张甲", result.rawKey)
    }

    @Test
    fun `音节归一_表内大写与空白折叠为无调小写`() {
        val foldedTable = mapOf("张" to " ZHANG ")
        val result = generatedOf(build("张", foldedTable))
        assertEquals("zhang", result.keyModel.key)
    }

    @Test
    fun `表值空白_按未命中处理整体回退`() {
        val blankTable = mapOf("张" to "   ")
        val result = fallbackOf(build("张", blankTable))
        assertEquals(FallbackReason.MISSING_TRANSLITERATION, result.reason)
    }
}
