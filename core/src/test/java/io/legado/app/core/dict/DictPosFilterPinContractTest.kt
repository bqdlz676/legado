package io.legado.app.core.dict

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [DictPosFilter] 回归 pin 契约测试（决策表钉既有行为；纯 JVM，只用 org.junit，不引 Android / androidx / ui 类型）。
 *
 * 〔定位〕本件不新增口径、不引入新语义，只把 [DictPosFilter] / [PosTag] 既有公开入口的
 * 未被既有 [DictPosFilterTest] 钉死的决策分支逐条钉住：每条断言注释标注被 pin 的源码文件与行号。
 * 词性封闭集与去重口径沿用既有实现，不新增口径。
 *
 * 〔覆盖〕非法键与重复顺序号同批并发、词性键首尾空白归一、空串键落非法、降级白名单去重回报、
 * Submitted 事件白名单计数、重复组逐条留痕取原始键、反转输入整结论相等（确定序）。
 */
class DictPosFilterPinContractTest {

    /** 取 Filtered 分支；非该态直接红，避免空断言。 */
    private fun filtered(result: PosFilterResult): PosFilterResult.Filtered {
        assertTrue(result is PosFilterResult.Filtered)
        return result as PosFilterResult.Filtered
    }

    /** 取 Downgraded 分支；非该态直接红。 */
    private fun downgraded(result: PosFilterResult): PosFilterResult.Downgraded {
        assertTrue(result is PosFilterResult.Downgraded)
        return result as PosFilterResult.Downgraded
    }

    /** 取 Rejected 分支；非该态直接红。 */
    private fun rejected(result: PosFilterResult): PosFilterResult.Rejected {
        assertTrue(result is PosFilterResult.Rejected)
        return result as PosFilterResult.Rejected
    }

    // ---- 拒绝分支：并发 offense ----

    /** 非法词性键与重复顺序号同批出现：两类 offense 同时保留，不互相吞并。 */
    @Test
    fun pin_illegalKeyAndDuplicateOrderReportedTogether() {
        // DictPosFilter.kt:67-78 illegalOffenses 逐条收集非法键
        // DictPosFilter.kt:81 duplicateOffenses 收集重复顺序号；L83 两类合并，L84-90 整批拒绝
        val result = rejected(
            DictPosFilter.filter(
                senses = listOf(
                    PosSense("n", "合法名词", 0),
                    PosSense("english", "越界键", 1),
                    PosSense("v", "重复甲", 2),
                    PosSense("adj", "重复乙", 2),
                ),
                whitelist = listOf(PosTag.NOUN),
            ),
        )
        val kinds = result.offenses.map { it.kind }.toSet()
        assertTrue(kinds.contains(PosFilterOffense.Kind.ILLEGAL_POS_KEY))
        assertTrue(kinds.contains(PosFilterOffense.Kind.DUPLICATE_ORDER))
    }

    /** 空串词性键归一后仍为空：落 ILLEGAL_POS_KEY，offense 回传原始空串键名。 */
    @Test
    fun pin_emptyPosKeyRejectedAsIllegal() {
        // DictPosFilterState.kt:77 fromCode: raw.trim().lowercase()；L79 归一后为空串返回 null
        // DictPosFilter.kt:67-78 任一封闭集校验不过即落 ILLEGAL_POS_KEY，带顺序号与原始键名
        val result = rejected(
            DictPosFilter.filter(
                senses = listOf(PosSense("", "空键义项", 0)),
                whitelist = listOf(PosTag.NOUN),
            ),
        )
        val offense = result.offenses.single()
        assertEquals(PosFilterOffense.Kind.ILLEGAL_POS_KEY, offense.kind)
        assertEquals("", offense.offendingKey)
    }

    /** 重复顺序号组内每条各记一条，offendingKey 取该条词性键原始写法（不归一改写）。 */
    @Test
    fun pin_duplicateOrderGroupRecordsEveryMemberRawKey() {
        // DictPosFilter.kt:150-158 同号组内 flatMap 逐条成 offense，键名取该条 posKey 原始写法
        val result = rejected(
            DictPosFilter.filter(
                senses = listOf(
                    PosSense("N", "大写名词", 2),
                    PosSense("v", "动词", 2),
                ),
                whitelist = listOf(PosTag.NOUN),
            ),
        )
        assertEquals(2, result.offenses.size)
        assertTrue(result.offenses.all { it.kind == PosFilterOffense.Kind.DUPLICATE_ORDER })
        assertEquals(listOf("N", "v"), result.offenses.map { it.offendingKey })
    }

    // ---- 归一比对 ----

    /** 词性键首尾空白被 trim 后命中封闭集；输出义项保留原始键写法，归一仅用于比对。 */
    @Test
    fun pin_posKeySurroundingSpacesTrimmed() {
        // DictPosFilterState.kt:77 fromCode: raw?.trim()?.lowercase() 归一后比对代码
        // DictPosFilter.kt:96-101 封闭集已验明后按白名单保留 / 剔除
        val result = filtered(
            DictPosFilter.filter(
                senses = listOf(PosSense(" n ", "带空格名词", 0)),
                whitelist = listOf(PosTag.NOUN),
            ),
        )
        assertEquals(1, result.keptCount)
        assertEquals(" n ", result.senses.single().posKey)
    }

    // ---- 降级 / 留痕计数 ----

    /** 零命中降级：白名单重复条目去重后回报，Downgraded.whitelist 长度按去重后计。 */
    @Test
    fun pin_downgradedWhitelistDeduplicatedAndReported() {
        // DictPosFilter.kt:34 allowed = whitelist.distinct()；L119 Downgraded.whitelist 回报去重后白名单
        val result = downgraded(
            DictPosFilter.filter(
                senses = listOf(PosSense("adj", "形容词义", 0)),
                whitelist = listOf(PosTag.NOUN, PosTag.NOUN),
            ),
        )
        assertEquals(1, result.whitelist.size)
        assertEquals(PosTag.NOUN, result.whitelist.single())
    }

    /** 命中态 Submitted 事件：白名单计数按去重后条数记，输入计数按原始义项条数记。 */
    @Test
    fun pin_submittedEventReportsDeduplicatedWhitelistCount() {
        // DictPosFilter.kt:104-106 Submitted(inputCount, whitelistCount)，whitelistCount 取去重后 allowed.size
        val result = filtered(
            DictPosFilter.filter(
                senses = listOf(PosSense("n", "名词义", 0)),
                whitelist = listOf(PosTag.NOUN, PosTag.NOUN, PosTag.VERB),
            ),
        )
        val submitted = result.events.filterIsInstance<PosFilterEvent.Submitted>().single()
        assertEquals(1, submitted.inputCount)
        assertEquals(2, submitted.whitelistCount)
    }

    // ---- 确定序 ----

    /** 输入次序反转，过滤结论逐字段一致：输出只认 order 稳定排序，不依赖 hash 序。 */
    @Test
    fun pin_reversedInputYieldsEqualFilteredResult() {
        // DictPosFilter.kt:125-126 kept / dropped 均 sortedBy { it.order } 稳定排序
        val senses = listOf(
            PosSense("n", "甲", 0),
            PosSense("v", "乙", 1),
            PosSense("adj", "丙", 2),
        )
        val first = DictPosFilter.filter(senses, listOf(PosTag.NOUN, PosTag.ADVERB))
        val second = DictPosFilter.filter(senses.reversed(), listOf(PosTag.NOUN, PosTag.ADVERB))
        assertEquals(first, second)
    }
}
