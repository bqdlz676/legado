package io.legado.app.core.dict

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [DictPosFilter] 词性白名单过滤单测（纯 JVM，只用 org.junit，不引 Android / androidx / ui 类型）。
 *
 * 覆盖：单白名单单命中、多白名单、零命中降级、部分命中、非法词性键拒绝（带键名）、
 * 顺序号重复拒绝、空白名单拒绝、稳定升序、幂等、单一义项、全命中、条数回报、
 * 降级原因透传、大样本抽样、大小写归一、确定序、空输入拒绝、剔除留痕带文本、
 * 白名单去重、降级按序展示全部；每条用例标注「改坏哪条规则会红」。
 */
class DictPosFilterTest {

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

    // ---- 主路径：命中过滤 ----

    /** 单白名单单命中：名词义项保留，其余剔除；改坏白名单匹配会红。 */
    @Test
    fun singleWhitelistSingleHit() {
        val result = filtered(
            DictPosFilter.filter(
                senses = listOf(
                    PosSense("n", "民众，人民大众", 0),
                    PosSense("v", "召集人做某事", 1),
                ),
                whitelist = listOf(PosTag.NOUN),
            ),
        )
        assertEquals(1, result.keptCount)
        assertEquals(1, result.droppedCount)
        assertEquals(listOf(0), result.senses.map { it.order })
        assertEquals("民众，人民大众", result.senses.first().text)
    }

    /** 多白名单：名词 / 动词同时在列，两类都保留；改坏多值匹配会红。 */
    @Test
    fun multiWhitelistHitsBoth() {
        val result = filtered(
            DictPosFilter.filter(
                senses = listOf(
                    PosSense("adj", "好看的样子", 0),
                    PosSense("n", "树木", 1),
                    PosSense("v", "站立", 2),
                ),
                whitelist = listOf(PosTag.NOUN, PosTag.VERB),
            ),
        )
        assertEquals(2, result.keptCount)
        assertEquals(1, result.droppedCount)
        assertEquals(listOf(1, 2), result.senses.map { it.order })
    }

    /** 部分命中：白名单外义项逐条进剔除留痕；改坏剔除分支会红。 */
    @Test
    fun partialHitKeepsAndDrops() {
        val result = filtered(
            DictPosFilter.filter(
                senses = listOf(
                    PosSense("adv", "很", 0),
                    PosSense("n", "花", 1),
                    PosSense("conj", "和", 2),
                    PosSense("v", "开", 3),
                ),
                whitelist = listOf(PosTag.NOUN),
            ),
        )
        assertEquals(1, result.keptCount)
        assertEquals(3, result.droppedCount)
        val droppedOrders = result.events
            .filterIsInstance<PosFilterEvent.Dropped>()
            .map { it.order }
        assertEquals(listOf(0, 2, 3), droppedOrders)
    }

    /** 全命中：白名单覆盖全部词性，剔除条数为 0；改坏全留路径会红。 */
    @Test
    fun allSensesHit() {
        val result = filtered(
            DictPosFilter.filter(
                senses = listOf(
                    PosSense("n", "甲", 0),
                    PosSense("v", "乙", 1),
                ),
                whitelist = listOf(PosTag.NOUN, PosTag.VERB),
            ),
        )
        assertEquals(2, result.keptCount)
        assertEquals(0, result.droppedCount)
        assertEquals(listOf(0, 1), result.senses.map { it.order })
    }

    /** 单一义项：命中即保留，条数回报 1 / 0；改坏单条边界会红。 */
    @Test
    fun singleSensePasses() {
        val result = filtered(
            DictPosFilter.filter(
                senses = listOf(PosSense("pron", "我", 0)),
                whitelist = listOf(PosTag.PRONOUN),
            ),
        )
        assertEquals(1, result.keptCount)
        assertEquals(0, result.droppedCount)
        assertEquals("我", result.senses.single().text)
    }

    // ---- 降级路径 ----

    /** 白名单零命中：降级展示全部，不返回空；改坏降级分支会红（可能吐空列表）。 */
    @Test
    fun noHitDowngradesShowAll() {
        val senses = listOf(
            PosSense("adj", "红的", 0),
            PosSense("adj", "大的", 1),
        )
        val result = downgraded(
            DictPosFilter.filter(senses = senses, whitelist = listOf(PosTag.VERB)),
        )
        assertEquals(2, result.senses.size)
        assertEquals(listOf(0, 1), result.senses.map { it.order })
    }

    /** 降级原因透传：原因文案含「白名单无命中」「展示全部」；改坏原因透传会红。 */
    @Test
    fun downgradeReasonPassedThrough() {
        val result = downgraded(
            DictPosFilter.filter(
                senses = listOf(PosSense("num", "三", 0)),
                whitelist = listOf(PosTag.NOUN),
            ),
        )
        assertTrue(result.reason.contains("白名单无命中"))
        assertTrue(result.reason.contains("展示全部"))
        val applied = result.events.filterIsInstance<PosFilterEvent.DowngradeApplied>().single()
        assertEquals(result.reason, applied.reason)
        assertEquals(1, applied.shownCount)
    }

    /** 降级态同样按顺序号升序展示全部；改坏降级排序会红。 */
    @Test
    fun downgradeShowsAllInOrder() {
        val result = downgraded(
            DictPosFilter.filter(
                senses = listOf(
                    PosSense("n", "后", 2),
                    PosSense("n", "先", 0),
                    PosSense("n", "中", 1),
                ),
                whitelist = listOf(PosTag.VERB),
            ),
        )
        assertEquals(listOf(0, 1, 2), result.senses.map { it.order })
        assertEquals(listOf("先", "中", "后"), result.senses.map { it.text })
    }

    // ---- 拒绝路径 ----

    /** 非法词性键拒绝：offense 带类别、顺序号与原始键名；改坏封闭集校验会红。 */
    @Test
    fun illegalPosKeyRejectedWithKeyName() {
        val result = rejected(
            DictPosFilter.filter(
                senses = listOf(
                    PosSense("n", "合法名词", 0),
                    PosSense("english", "越界键", 1),
                ),
                whitelist = listOf(PosTag.NOUN),
            ),
        )
        assertEquals(1, result.offenses.size)
        val offense = result.offenses.single()
        assertEquals(PosFilterOffense.Kind.ILLEGAL_POS_KEY, offense.kind)
        assertEquals(1, offense.order)
        assertEquals("english", offense.offendingKey)
        assertTrue(offense.reason.contains("english"))
    }

    /** 顺序号重复拒绝：同批两个义项同号，整批拒绝不替选先后；改坏唯一性校验会红。 */
    @Test
    fun duplicateOrderRejected() {
        val result = rejected(
            DictPosFilter.filter(
                senses = listOf(
                    PosSense("n", "甲", 3),
                    PosSense("v", "乙", 3),
                ),
                whitelist = listOf(PosTag.NOUN),
            ),
        )
        assertTrue(result.offenses.all { it.kind == PosFilterOffense.Kind.DUPLICATE_ORDER })
        assertEquals(2, result.offenses.size)
        assertTrue(result.offenses.all { it.order == 3 })
    }

    /** 空白名单拒绝：不猜默认词性，整批拒绝并带空名单类别；改坏白名单闸会红。 */
    @Test
    fun emptyWhitelistRejected() {
        val result = rejected(
            DictPosFilter.filter(
                senses = listOf(PosSense("n", "甲", 0)),
                whitelist = emptyList(),
            ),
        )
        assertEquals(PosFilterOffense.Kind.EMPTY_WHITELIST, result.offenses.single().kind)
        assertTrue(result.reason.contains("白名单为空"))
    }

    /** 空输入拒绝：降级态不挂空清单，空义项列表走拒绝；改坏空输入闸会红。 */
    @Test
    fun emptyInputRejected() {
        val result = rejected(
            DictPosFilter.filter(senses = emptyList(), whitelist = listOf(PosTag.NOUN)),
        )
        assertEquals(PosFilterOffense.Kind.EMPTY_SENSES, result.offenses.single().kind)
    }

    // ---- 排序 / 确定性 / 归一 ----

    /** 顺序号稳定升序：输入乱序，输出仍按 order 升序；改坏稳定排序会红。 */
    @Test
    fun stableOrderAscending() {
        val result = filtered(
            DictPosFilter.filter(
                senses = listOf(
                    PosSense("v", "三", 2),
                    PosSense("v", "一", 0),
                    PosSense("v", "二", 1),
                ),
                whitelist = listOf(PosTag.VERB),
            ),
        )
        assertEquals(listOf(0, 1, 2), result.senses.map { it.order })
        assertEquals(listOf("一", "二", "三"), result.senses.map { it.text })
    }

    /** 幂等：同一输入连调两次，结论逐字段一致；改坏纯函数性（引入可变状态）会红。 */
    @Test
    fun idempotentSameInput() {
        val senses = listOf(
            PosSense("n", "甲", 0),
            PosSense("v", "乙", 1),
            PosSense("adj", "丙", 2),
        )
        val first = DictPosFilter.filter(senses, listOf(PosTag.NOUN, PosTag.ADJECTIVE))
        val second = DictPosFilter.filter(senses, listOf(PosTag.NOUN, PosTag.ADJECTIVE))
        assertEquals(first, second)
    }

    /** 确定序：同一批义项两种输入次序，过滤后按 order 对齐的结论一致，不依赖 hash 序；改坏确定性会红。 */
    @Test
    fun deterministicOrderNoHashDependence() {
        val sensesA = listOf(
            PosSense("n", "甲", 0),
            PosSense("v", "乙", 1),
            PosSense("n", "丙", 2),
        )
        val sensesB = sensesA.reversed()
        val resultA = filtered(DictPosFilter.filter(sensesA, listOf(PosTag.NOUN)))
        val resultB = filtered(DictPosFilter.filter(sensesB, listOf(PosTag.NOUN)))
        assertEquals(resultA.senses.map { it.order }, resultB.senses.map { it.order })
        assertEquals(resultA.senses.map { it.text }, resultB.senses.map { it.text })
    }

    /** 词性键大小写归一：大写 / 混写键与封闭集代码视为同键；改坏归一比对会红。 */
    @Test
    fun caseInsensitivePosKey() {
        val result = filtered(
            DictPosFilter.filter(
                senses = listOf(
                    PosSense("N", "大写名词", 0),
                    PosSense("V", "大写动词", 1),
                ),
                whitelist = listOf(PosTag.NOUN, PosTag.VERB),
            ),
        )
        assertEquals(2, result.keptCount)
        assertEquals(listOf(0, 1), result.senses.map { it.order })
    }

    // ---- 条数回报 / 留痕 / 白名单去重 ----

    /** 过滤条数回报：keptCount / droppedCount 与清单长度一致，且等于输入总数；改坏计数会红。 */
    @Test
    fun countsReported() {
        val senses = listOf(
            PosSense("n", "甲", 0),
            PosSense("v", "乙", 1),
            PosSense("adj", "丙", 2),
            PosSense("adv", "丁", 3),
        )
        val result = filtered(
            DictPosFilter.filter(senses, listOf(PosTag.NOUN, PosTag.ADVERB)),
        )
        assertEquals(2, result.keptCount)
        assertEquals(2, result.droppedCount)
        assertEquals(result.senses.size, result.keptCount)
        assertEquals(result.keptCount + result.droppedCount, senses.size)
    }

    /** 剔除留痕带释义原文：被剔除条目的文本可回源比对；改坏留痕字段会红。 */
    @Test
    fun droppedTraceCarriesText() {
        val result = filtered(
            DictPosFilter.filter(
                senses = listOf(
                    PosSense("n", "保留条目", 0),
                    PosSense("v", "剔除条目", 1),
                ),
                whitelist = listOf(PosTag.NOUN),
            ),
        )
        val dropped = result.events.filterIsInstance<PosFilterEvent.Dropped>().single()
        assertEquals(1, dropped.order)
        assertEquals("v", dropped.posKey)
        assertEquals("剔除条目", dropped.text)
    }

    /** 白名单重复条目自动去重：生效白名单长度按去重后计；改坏去重会红。 */
    @Test
    fun whitelistDedup() {
        val result = filtered(
            DictPosFilter.filter(
                senses = listOf(PosSense("n", "甲", 0)),
                whitelist = listOf(PosTag.NOUN, PosTag.NOUN, PosTag.NOUN),
            ),
        )
        assertEquals(1, result.whitelist.size)
        assertEquals(PosTag.NOUN, result.whitelist.single())
    }

    /** 大样本抽样：200 条名 / 动交替，白名单名词；抽样核对保留全为名词、剔除全为动词、计数对齐。 */
    @Test
    fun largeSampleSpotCheck() {
        val senses = (0 until 200).map { index ->
            if (index % 2 == 0) {
                PosSense("n", "名词义 $index", index)
            } else {
                PosSense("v", "动词义 $index", index)
            }
        }
        val result = filtered(
            DictPosFilter.filter(senses, listOf(PosTag.NOUN)),
        )
        assertEquals(100, result.keptCount)
        assertEquals(100, result.droppedCount)
        assertTrue(result.senses.all { PosTag.fromCode(it.posKey) == PosTag.NOUN })
        assertEquals((0 until 200 step 1).filter { it % 2 == 0 }, result.senses.map { it.order })
        val droppedEvents = result.events.filterIsInstance<PosFilterEvent.Dropped>()
        assertTrue(droppedEvents.all { PosTag.fromCode(it.posKey) == PosTag.VERB })
    }
}
