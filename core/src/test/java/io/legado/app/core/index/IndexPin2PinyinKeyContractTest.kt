package io.legado.app.core.index

import io.legado.app.core.index.PinyinKeyState.FallbackReason
import io.legado.app.core.index.PinyinKeyState.MAX_ENTRY_LENGTH
import io.legado.app.core.index.PinyinKeyState.MAX_KEY_LENGTH
import io.legado.app.core.index.PinyinKeyState.MAX_SYLLABLES
import io.legado.app.core.index.PinyinKeyState.PinyinKeyResult
import io.legado.app.core.index.PinyinKeyState.RejectReason
import io.legado.app.core.index.PinyinKeyState.SYLLABLE_SEPARATOR
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [PinyinKeyBuilder] 回归 pin2 契约测试（决策表钉既有行为；纯 JVM，只用 org.junit，
 * 不引 android / androidx / io.legado.app.ui.* 类型）。
 *
 * 〔定位〕本件不新增口径、不引入新语义，只把 [PinyinKeyBuilder] / [PinyinKeyState]
 * 既有公开入口的分支行为逐条钉死；每条断言注释标注被 pin 的源码文件与行号。阈值沿用
 * [MAX_ENTRY_LENGTH] / [MAX_SYLLABLES] / [MAX_KEY_LENGTH] 当前取值；源码常量无注释处
 * 写「沿用既有实现，不新增口径」。
 *
 * 〔与 WB205 边界〕WB205 三件钉别名归并 / 去重 / 热度排序；本件只钉「词条 → 全拼排序键」
 * 的闸门、回退与比较序，不替多音字消歧件改候选，不做字母分桶。
 */
class IndexPin2PinyinKeyContractTest {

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
        else -> error("预期 Generated，实得 $result")
    }

    private fun fallbackOf(result: PinyinKeyResult) = when (result) {
        is PinyinKeyResult.Fallback -> result
        else -> error("预期 Fallback，实得 $result")
    }

    private fun rejectedOf(result: PinyinKeyResult) = when (result) {
        is PinyinKeyResult.Rejected -> result
        else -> error("预期 Rejected，实得 $result")
    }

    // ---- 拒绝分支：闸序 ----

    /** 闸一先于闸三：词条空白即使转写表为空，也落 EMPTY_ENTRY，不先报空表。 */
    @Test
    fun pin_gateOrder_emptyEntryCheckedBeforeEmptyTable() {
        // PinyinKeyBuilder.kt:46 词条先 trim；49-57 闸一 EMPTY_ENTRY
        // PinyinKeyBuilder.kt:71-79 闸三 EMPTY_TABLE 在闸一之后
        val rejected = rejectedOf(build("   ", emptyMap()))
        assertEquals(RejectReason.EMPTY_ENTRY, rejected.reason)
    }

    /** 闸四先于闸五：表键非法即使词条音节数超上限，也落 NON_SINGLE_CHAR_KEY。 */
    @Test
    fun pin_gateOrder_nonSingleKeyCheckedBeforeSyllableLimit() {
        // PinyinKeyBuilder.kt:82-91 闸四：表键 trim 后非单字符 → NON_SINGLE_CHAR_KEY
        // PinyinKeyBuilder.kt:95-103 闸五音节数上限在闸四之后
        val badTable = mapOf("张三" to "zhangsan")
        val overEntry = "张".repeat(MAX_SYLLABLES + 1)
        val rejected = rejectedOf(build(overEntry, badTable))
        assertEquals(RejectReason.NON_SINGLE_CHAR_KEY, rejected.reason)
    }

    /** 词条长度边界：恰为上限长度不触长度闸；超一条才落 ENTRY_TOO_LONG。 */
    @Test
    fun pin_entryLength_boundary_exactlyLimitPassesLengthGate() {
        // PinyinKeyBuilder.kt:60 长度 > MAX_ENTRY_LENGTH 才拒绝；等于上限放行
        // PinyinKeyState.kt:41 MAX_ENTRY_LENGTH = 16（兜底取值，沿用既有实现，不新增口径）
        val atLimit = rejectedOf(build("张".repeat(MAX_ENTRY_LENGTH)))
        // 16 字已过长度闸，音节数 16 > 10，落到其后的音节闸
        assertEquals(RejectReason.OVER_SYLLABLE_LIMIT, atLimit.reason)

        val overLimit = rejectedOf(build("张".repeat(MAX_ENTRY_LENGTH + 1)))
        assertEquals(RejectReason.ENTRY_TOO_LONG, overLimit.reason)
    }

    /** 表键为空串同样非单字符：trim 长度 0 ≠ 1，整条拒绝。 */
    @Test
    fun pin_nonSingleCharKey_emptyStringKeyRejected() {
        // PinyinKeyBuilder.kt:82 firstOrNull { it.trim().length != 1 }
        // PinyinKeyBuilder.kt:85-91 命中非法键 → NON_SINGLE_CHAR_KEY
        val badTable = mapOf("" to "zhang")
        val rejected = rejectedOf(build("张", badTable))
        assertEquals(RejectReason.NON_SINGLE_CHAR_KEY, rejected.reason)
    }

    // ---- 命中 / 回退边界 ----

    /** 命中占少数按「hitCount ≤ misses」判：一比一打平整体回退；二比一多数仍出键。 */
    @Test
    fun pin_missTie_fallbackOnTie_majorityStillGenerated() {
        // PinyinKeyBuilder.kt:118 hitCount = 音节数 - 未命中数
        // PinyinKeyBuilder.kt:121 misses 非空且 hitCount <= misses.size → MISSING_TRANSLITERATION
        val tie = fallbackOf(build("张甲")) // 1 命中 : 1 未命中，打平回退
        assertEquals(FallbackReason.MISSING_TRANSLITERATION, tie.reason)
        assertEquals("张甲", tie.rawKey)

        val majority = generatedOf(build("张三甲")) // 2 命中 : 1 未命中，多数出键
        assertTrue(majority.keyModel.fallback)
        assertEquals("zhang-san-甲", majority.keyModel.key)
    }

    /** 回退态原字键取归一词条（trim 后），不留首尾空白。 */
    @Test
    fun pin_fallbackRawKey_isTrimmedEntry() {
        // PinyinKeyBuilder.kt:124-125 Fallback.entry / rawKey = normalizedEntry（trim 后）
        val fallback = fallbackOf(build("  甲乙  "))
        assertEquals("甲乙", fallback.entry)
        assertEquals("甲乙", fallback.rawKey)
    }

    /** 已生成态模型：词条存 trim 形式，纯全拼命中回退标记为 false。 */
    @Test
    fun pin_generatedModel_entryTrimmedAndPureHitFlagFalse() {
        // PinyinKeyBuilder.kt:147-152 PinyinKey(entry = normalizedEntry, fallback = partialMiss)
        val generated = generatedOf(build("  张三 "))
        assertEquals("张三", generated.keyModel.entry)
        assertEquals("zhang-san", generated.keyModel.key)
        assertFalse(generated.keyModel.fallback)
    }

    // ---- 比较序 ----

    /** 比较序：拒绝态按原始词条兜底键比较（拒绝条目本应由调用方先筛除）。 */
    @Test
    fun pin_compare_rejectedFallsBackToRawEntry() {
        // PinyinKeyBuilder.kt:172 拒绝态 effectiveKey = result.rawEntry
        // PinyinKeyBuilder.kt:163-164 compare 按有效键字典序
        val left = rejectedOf(build("乙", emptyMap()))
        val right = rejectedOf(build("甲", emptyMap()))
        assertEquals(left.rawEntry.compareTo(right.rawEntry), PinyinKeyBuilder.compare(left, right))
    }

    // ---- 幂等 ----

    /** 纯函数：同词条同表两次调用逐字段一致。 */
    @Test
    fun pin_idempotent_sameInputSameResult() {
        // PinyinKeyBuilder.kt:31 纯函数约束：同输入两次调用结论逐字段一致
        val first = build("张三丰").toString()
        val second = build("张三丰").toString()
        assertEquals(first, second)
    }

    /** 冻结常量钉当前取值；沿用既有实现，不新增口径。 */
    @Test
    fun pin_constants_frozen() {
        // PinyinKeyState.kt:41 MAX_ENTRY_LENGTH = 16（兜底取值，规格无逐字条文）
        assertEquals(16, MAX_ENTRY_LENGTH)
        // PinyinKeyState.kt:50 MAX_SYLLABLES = 10（兜底取值，规格无逐字条文）
        assertEquals(10, MAX_SYLLABLES)
        // PinyinKeyState.kt:58 MAX_KEY_LENGTH = 128（兜底取值，规格无逐字条文）
        assertEquals(128, MAX_KEY_LENGTH)
        // PinyinKeyState.kt:63 音节固定分隔符为连字符，键内无空白字符
        assertEquals("-", SYLLABLE_SEPARATOR)
    }
}
