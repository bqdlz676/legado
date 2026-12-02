package io.legado.app.core.chronicle

import io.legado.app.core.chronicle.YuelingCardPlannerContract.BodyRowKey
import io.legado.app.core.chronicle.YuelingCardPlannerContract.CardInput
import io.legado.app.core.chronicle.YuelingCardPlannerContract.CardStatus
import io.legado.app.core.chronicle.YuelingCardPlannerContract.FontSizeTier
import io.legado.app.core.chronicle.YuelingCardPlannerContract.SourceAnchor
import io.legado.app.core.chronicle.YuelingCardPlannerContract.YuelingCardResult
import io.legado.app.core.chronicle.YuelingCardPlannerContract.Contract
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [YuelingCardPlannerContract] 月令卡三区裁决单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：头部固定键序、正文行固定行序与折叠不丢行、出处四字段齐全才完整、
 * 四态降级互斥且缺失字段逐条上报、纯函数同输入同输出；每条用例标注「改坏哪条生产规则会让它红」。
 */
class YuelingCardPlannerTest {

    /** 完整路径入参夹具：立春 / 寅月 / 初候东风解冻 / 六类正文行键 / 出处四字段齐全。 */
    private fun completeInput(
        solarTermIndex: Int? = 1,
        solarTermName: String? = "立春",
        monthBranch: String = "寅",
        houName: String? = "东风解冻",
        expanded: Boolean = false,
        fontSizeTier: FontSizeTier = FontSizeTier.MEDIUM,
        dateLabel: String? = "正月",
        phenologyKey: String? = "phenology.lichun.1",
        weatherKey: String? = "weather.lichun",
        xiuKey: String? = "xiu.mengchun",
        lüKey: String? = "lü.huangzhong",
        elementKey: String? = "element.mu",
        edictKey: String? = "edict.mengchun",
        source: SourceAnchor? = SourceAnchor("礼记", "月令", "yueling.mengchun", 875),
    ): CardInput = CardInput(
        solarTermIndex = solarTermIndex,
        solarTermName = solarTermName,
        monthBranch = monthBranch,
        houName = houName,
        region = null,
        expanded = expanded,
        fontSizeTier = fontSizeTier,
        dateLabel = dateLabel,
        phenologyKey = phenologyKey,
        weatherKey = weatherKey,
        xiuKey = xiuKey,
        lüKey = lüKey,
        elementKey = elementKey,
        edictKey = edictKey,
        source = source,
    )

    /** 取完整结论；非 COMPLETE 直接失败，避免把降级结论当基线用。 */
    private fun complete(result: YuelingCardResult): YuelingCardResult {
        assertTrue("期望 COMPLETE，实得 ${result.status}", result.status == CardStatus.COMPLETE)
        return result
    }

    @Test
    fun `完整路径三区齐全且状态为完整`() {
        // 红点：任一闸门口径放宽导致缺字段也落 COMPLETE，状态断言会红。
        val result = complete(Contract.plan(completeInput()))
        assertEquals(4, result.header.size)
        assertEquals(6, result.bodyRows.size)
        assertNotNull(result.sourceRow)
        assertTrue(result.sourceRow!!.complete)
        assertTrue(result.missingFields.isEmpty())
    }

    @Test
    fun `头部键序固定为节气月建候名日期`() {
        // 红点：头部键序被打乱或漏键，键名序列断言会红。
        val result = complete(Contract.plan(completeInput()))
        assertEquals(
            listOf(Contract.KEY_TERM, Contract.KEY_MONTH_BRANCH, Contract.KEY_HOU, Contract.KEY_DATE),
            result.header.map { it.key },
        )
        assertEquals("立春", result.header.first { it.key == Contract.KEY_TERM }.value)
        assertEquals("寅", result.header.first { it.key == Contract.KEY_MONTH_BRANCH }.value)
    }

    @Test
    fun `正文行类别序固定为物候天气星宿律五行宜忌`() {
        // 红点：行序被调换，类别键序列断言会红。
        val result = complete(Contract.plan(completeInput()))
        assertEquals(
            listOf(
                BodyRowKey.PHENOLOGY, BodyRowKey.WEATHER, BodyRowKey.XIU,
                BodyRowKey.LÜ, BodyRowKey.ELEMENT, BodyRowKey.EDICT,
            ),
            result.bodyRows.map { it.key },
        )
        assertEquals(0, result.bodyRows.first { it.key == BodyRowKey.PHENOLOGY }.order)
        assertEquals(5, result.bodyRows.last { it.key == BodyRowKey.EDICT }.order)
    }

    @Test
    fun `初候名为空落缺候降级并上报候名字段`() {
        // 红点：候名被静默填默认值或不落缺候态，状态与缺失清单断言会红。
        val result = Contract.plan(completeInput(houName = null))
        assertEquals(CardStatus.MISSING_HOU, result.status)
        assertTrue(result.missingFields.contains(Contract.FIELD_HOU))
        assertFalse(result.header.any { it.key == Contract.KEY_HOU })
    }

    @Test
    fun `出处缺书名落缺出处降级且出处行隐藏`() {
        // 红点：缺书名仍出出处行或落完整态，状态 / sourceRow 断言会红。
        val badSource = SourceAnchor("", "月令", "yueling.mengchun", 875)
        val result = Contract.plan(completeInput(source = badSource))
        assertEquals(CardStatus.MISSING_SOURCE, result.status)
        assertTrue(result.missingFields.contains(Contract.FIELD_BOOK))
        assertNull(result.sourceRow)
    }

    @Test
    fun `出处行号为null落缺出处降级并上报行号字段`() {
        // 红点：行号缺失被当作 0 或默认行号放过，缺失字段断言会红。
        val badSource = SourceAnchor("礼记", "月令", "yueling.mengchun", null)
        val result = Contract.plan(completeInput(source = badSource))
        assertEquals(CardStatus.MISSING_SOURCE, result.status)
        assertTrue(result.missingFields.contains(Contract.FIELD_LINE_NO))
    }

    @Test
    fun `出处行号为零亦判缺行号`() {
        // 红点：行号 ≤0 被夹取为有效行号，状态断言会红。
        val badSource = SourceAnchor("礼记", "月令", "yueling.mengchun", 0)
        val result = Contract.plan(completeInput(source = badSource))
        assertEquals(CardStatus.MISSING_SOURCE, result.status)
        assertTrue(result.missingFields.contains(Contract.FIELD_LINE_NO))
    }

    @Test
    fun `出处缺篇名与锚点id双双上报不静默择一`() {
        // 红点：双缺口只报其一，缺失清单断言会红。
        val badSource = SourceAnchor("礼记", "", "", 875)
        val result = Contract.plan(completeInput(source = badSource))
        assertEquals(CardStatus.MISSING_SOURCE, result.status)
        assertTrue(result.missingFields.contains(Contract.FIELD_SECTION))
        assertTrue(result.missingFields.contains(Contract.FIELD_ANCHOR_ID))
    }

    @Test
    fun `节气序号越界落表外降级`() {
        // 红点：越界位次被夹取到首末节气，状态断言会红。
        listOf(0, -1, 25, 240).forEach { index ->
            val result = Contract.plan(completeInput(solarTermIndex = index, solarTermName = null))
            assertEquals(CardStatus.OUT_OF_RANGE, result.status)
            assertTrue(result.missingFields.contains(Contract.FIELD_TERM))
        }
    }

    @Test
    fun `节气名未登记落表外降级`() {
        // 红点：未登记节气被就近猜近义节气，状态断言会红。
        val result = Contract.plan(completeInput(solarTermIndex = null, solarTermName = "立春子"))
        assertEquals(CardStatus.OUT_OF_RANGE, result.status)
        assertTrue(result.missingFields.contains(Contract.FIELD_TERM))
    }

    @Test
    fun `位次与名称互校不一致落表外不静默择一`() {
        // 红点：位次与名称冲突时任取其一而不判错，状态断言会红。
        val result = Contract.plan(completeInput(solarTermIndex = 1, solarTermName = "雨水"))
        assertEquals(CardStatus.OUT_OF_RANGE, result.status)
    }

    @Test
    fun `月建为空或不在十二地支落表外降级`() {
        // 红点：月建空白 / 非法地支被放行，状态断言会红。
        val blank = Contract.plan(completeInput(monthBranch = ""))
        assertEquals(CardStatus.OUT_OF_RANGE, blank.status)
        assertTrue(blank.missingFields.contains(Contract.FIELD_MONTH_BRANCH))
        val illegal = Contract.plan(completeInput(monthBranch = "甲"))
        assertEquals(CardStatus.OUT_OF_RANGE, illegal.status)
        assertTrue(illegal.missingFields.contains(Contract.FIELD_MONTH_BRANCH))
    }

    @Test
    fun `折叠超容量时仅前容量行可见溢出行标记可折叠`() {
        // 红点：折叠态丢行或溢出行未标可折叠，可见行数 / 折叠标记断言会红。
        val result = Contract.plan(completeInput(expanded = false, fontSizeTier = FontSizeTier.MEDIUM))
        assertEquals(3, result.fold.capacity)
        assertEquals(3, result.fold.visibleRowCount)
        assertEquals(3, result.fold.overflowRowCount)
        assertTrue(result.fold.expandable)
        assertFalse(result.fold.expanded)
        result.bodyRows.forEach { row ->
            assertEquals(row.order >= 3, row.collapsible)
            assertEquals(row.order >= 3, row.collapsed)
        }
    }

    @Test
    fun `展开态全部可见且无折叠行`() {
        // 红点：展开后仍隐藏溢出行，可见行数 / collapsed 断言会红。
        val result = Contract.plan(completeInput(expanded = true, fontSizeTier = FontSizeTier.MEDIUM))
        assertEquals(6, result.fold.visibleRowCount)
        assertEquals(0, result.fold.overflowRowCount)
        assertFalse(result.fold.expandable)
        assertTrue(result.bodyRows.all { !it.collapsed })
    }

    @Test
    fun `折叠不丢行：溢出行仍保留在全量正文清单`() {
        // 红点：折叠态截断删除溢出行，清单长度断言会红（规格 §4.5.3 折叠 + 展开，不截内容）。
        val folded = Contract.plan(completeInput(expanded = false))
        val expanded = Contract.plan(completeInput(expanded = true))
        assertEquals(expanded.bodyRows.size, folded.bodyRows.size)
        assertEquals(6, folded.bodyRows.size)
    }

    @Test
    fun `字号档容量小中大依次为二三四`() {
        // 红点：容量档位映射错档，容量断言会红；中档 3 行为规格 §4.5.3 原值。
        val small = Contract.plan(completeInput(fontSizeTier = FontSizeTier.SMALL))
        val medium = Contract.plan(completeInput(fontSizeTier = FontSizeTier.MEDIUM))
        val large = Contract.plan(completeInput(fontSizeTier = FontSizeTier.LARGE))
        assertEquals(2, small.fold.capacity)
        assertEquals(3, medium.fold.capacity)
        assertEquals(4, large.fold.capacity)
    }

    @Test
    fun `同日重复调用同输入结论逐字段相等`() {
        // 红点：裁决夹带可变状态或随机序，两次结果不相等断言会红。
        val first = Contract.plan(completeInput())
        val second = Contract.plan(completeInput())
        assertEquals(first, second)
    }

    @Test
    fun `连续一万次调用状态与正文行序稳定`() {
        // 红点：长循环内出现非确定性排序或状态漂移，逐轮比对断言会红。
        val baseline = Contract.plan(completeInput())
        repeat(10_000) {
            val result = Contract.plan(completeInput())
            assertEquals(baseline.status, result.status)
            assertEquals(baseline.bodyRows.map { it.key }, result.bodyRows.map { it.key })
        }
    }

    @Test
    fun `不同调用正文行类别序保持一致`() {
        // 红点：行序随输入漂移，两次类别序列断言会红。
        val first = Contract.plan(completeInput(solarTermIndex = 1, solarTermName = "立春"))
        val second = Contract.plan(completeInput(solarTermIndex = 4, solarTermName = "春分"))
        assertEquals(first.bodyRows.map { it.key }, second.bodyRows.map { it.key })
    }

    @Test
    fun `三区全空落降级态不抛异常且不留空串对`() {
        // 红点：空输入下崩、出空白头对或落完整态，状态 / 清单断言会红。
        val empty = CardInput(
            solarTermIndex = null,
            solarTermName = null,
            monthBranch = "",
            houName = null,
            region = null,
            expanded = false,
            fontSizeTier = FontSizeTier.MEDIUM,
            dateLabel = null,
            phenologyKey = null,
            weatherKey = null,
            xiuKey = null,
            lüKey = null,
            elementKey = null,
            edictKey = null,
            source = null,
        )
        val result = Contract.plan(empty)
        assertNotNull(result)
        assertEquals(CardStatus.OUT_OF_RANGE, result.status)
        assertTrue(result.header.isEmpty())
        assertTrue(result.bodyRows.isEmpty())
        assertNull(result.sourceRow)
        assertTrue(result.missingFields.contains(Contract.FIELD_BODY))
    }

    @Test
    fun `地域要素为null不影响完整裁决`() {
        // 红点：地域可空性被当成必填闸，完整路径被误降级，状态断言会红。
        val result = complete(Contract.plan(completeInput()))
        assertEquals(CardStatus.COMPLETE, result.status)
    }

    @Test
    fun `空白文案键对应行不入正文行`() {
        // 红点：空白键仍出空行，清单长度 / 类别断言会红（缺字段行不渲染）。
        val result = Contract.plan(completeInput(phenologyKey = ""))
        assertEquals(5, result.bodyRows.size)
        assertFalse(result.bodyRows.any { it.key == BodyRowKey.PHENOLOGY })
    }

    @Test
    fun `缺候与缺出处并存时取缺出处档且两缺口均上报`() {
        // 红点：多缺口只报状态不清单，或状态取反，优先级断言会红。
        val badSource = SourceAnchor("", "月令", "yueling.mengchun", 875)
        val result = Contract.plan(completeInput(houName = null, source = badSource))
        assertEquals(CardStatus.MISSING_SOURCE, result.status)
        assertTrue(result.missingFields.contains(Contract.FIELD_HOU))
        assertTrue(result.missingFields.contains(Contract.FIELD_BOOK))
    }

    @Test
    fun `行级锚点由出处id派生并携带原文行号`() {
        // 红点：行级锚点 id 不派生或丢行号，锚点字段断言会红。
        val result = complete(Contract.plan(completeInput()))
        val first = result.bodyRows.first()
        assertNotNull(first.anchor)
        assertEquals("yueling.mengchun.phenology", first.anchor!!.anchorId)
        assertEquals(875, first.anchor!!.lineNo)
    }

    @Test
    fun `出处不完整时正文行锚点一律为null`() {
        // 红点：缺出处仍挂行级死锚点，空值断言会红（不出死锚点 / 死按钮）。
        val badSource = SourceAnchor("", "月令", "yueling.mengchun", 875)
        val result = Contract.plan(completeInput(source = badSource))
        assertTrue(result.bodyRows.all { it.anchor == null })
    }

    @Test
    fun `门面对象委托契约结论与直调一致`() {
        // 红点：门面转发漏参数或改结论，两路径结果不相等断言会红。
        val viaContract = Contract.plan(completeInput())
        val viaFacade = YuelingCardPlanner.plan(completeInput())
        assertEquals(viaContract, viaFacade)
    }
}
