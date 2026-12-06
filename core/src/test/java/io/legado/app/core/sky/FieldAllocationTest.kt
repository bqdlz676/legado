package io.legado.app.core.sky

import io.legado.app.core.sky.FieldAllocationContract.AllocationEntry
import io.legado.app.core.sky.FieldAllocationContract.AllocationResult
import io.legado.app.core.sky.FieldAllocationContract.Contract
import io.legado.app.core.sky.FieldAllocationContract.RegionEntry
import io.legado.app.core.sky.FieldAllocationContract.ViewScheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [FieldAllocationContract] 二十八宿 ↔ 州域分野双向映射与高亮闭环单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：井宿 / 鬼宿 → 雍州秦（切片-26:155 判据3）；点雍州 → 井鬼高亮；
 * 输出按二十八宿稳定序与州表登记序；未知宿 / 未知州 / 空表 / 缺宿 / 孤儿州 / 清单外宿 /
 * 重复链接 / 跨州超限各落 sealed 分支；文案只出键不出中文。每条用例标注「改坏哪条规则会红」。
 */
class FieldAllocationTest {

    /** 注入一条测试链接。 */
    private fun entry(mansionId: String, regionId: String, stateKey: String = "", variant: Boolean = false) =
        AllocationEntry(mansionId, regionId, stateKey, "测试注入表", variant)

    /** 注入一条测试州登记。 */
    private fun region(regionId: String) = RegionEntry(regionId, "region.$regionId.name")

    @Test
    fun `内置分野表自检闭合四类清单全空`() {
        // 红点：内置表漏宿 / 孤儿州 / 清单外宿 / 重复链接，audit 对应清单断言会红。
        val report = Contract.audit()
        assertTrue(report.closed)
        assertTrue(report.missingMansions.isEmpty())
        assertTrue(report.orphanRegions.isEmpty())
        assertTrue(report.orphanMansions.isEmpty())
        assertTrue(report.duplicatedLinks.isEmpty())
    }

    @Test
    fun `二十八宿全覆盖表内宿集合与权威宿序逐字相等`() {
        // 红点：漏宿 / 多宿 / 宿序错位，集合与顺序断言会红。
        assertEquals(Contract.MANSION_COUNT, Contract.MANSION_IDS.size)
        assertEquals(Contract.MANSION_IDS, Contract.TABLE.map { it.mansionId }.distinct())
        assertEquals(Contract.MANSION_IDS.size, Contract.TABLE.size)
    }

    @Test
    fun `十二州全部被分野链接引用无孤儿州`() {
        // 红点：州表登记了无人挂载的州，orphanRegions 断言会红。
        val linked = Contract.TABLE.map { it.regionId }.distinct()
        assertEquals(Contract.REGIONS.map { it.regionId }.sorted(), linked.sorted())
    }

    @Test
    fun `点井宿裁决归属雍州脉冲目标与秦古国键`() {
        // 红点：井宿州归属错 / 脉冲目标口径错 / 古国键丢失，州 id 与键断言会红（判据3 正向）。
        val result = Contract.lookupMansion("jing") as AllocationResult.FromMansion
        assertEquals(1, result.regions.size)
        val hit = result.regions.first()
        assertEquals("yongzhou", hit.regionId)
        assertEquals("region.yongzhou.name", hit.nameKey)
        assertEquals("region:yongzhou", hit.pulseTargetId)
        assertEquals(listOf("state.qin"), hit.stateKeys)
        assertFalse(result.cappedCrossRegion)
    }

    @Test
    fun `点鬼宿同样归属雍州`() {
        // 红点：鬼宿未挂雍州（判据3 反向「井鬼高亮」缺一即红）。
        val result = Contract.lookupMansion("gui") as AllocationResult.FromMansion
        assertEquals("yongzhou", result.regions.first().regionId)
    }

    @Test
    fun `点雍州反查高亮集合为井鬼按宿序排列`() {
        // 红点：点州高亮漏宿 / 顺序颠倒 / 高亮州集缺失，宿 id 与高亮集断言会红（判据3 反向）。
        val result = Contract.lookupRegion("yongzhou") as AllocationResult.FromRegion
        assertEquals(listOf("jing", "gui"), result.mansions.map { it.mansionId })
        assertEquals(listOf("jing", "gui"), result.highlight.mansionIds)
        assertEquals(listOf("yongzhou"), result.highlight.regionIds)
        assertEquals("region.yongzhou.name", result.regionNameKey)
    }

    @Test
    fun `井宿雍州两向闭环成立`() {
        // 红点：回环只查单向或集合比对错，consistent 断言会红。
        val loop = Contract.checkClosedLoop("jing", "yongzhou")
        assertTrue(loop.consistent)
        assertEquals(2, loop.reasons.size)
    }

    @Test
    fun `鬼宿雍州闭环成立反向井宿豫州不闭环`() {
        // 红点：异向误判闭环，consistent 真假断言会红。
        assertTrue(Contract.checkClosedLoop("gui", "yongzhou").consistent)
        val wrong = Contract.checkClosedLoop("jing", "yuzhou")
        assertFalse(wrong.consistent)
        assertEquals(2, wrong.reasons.size)
    }

    @Test
    fun `点角宿归属兖州郑`() {
        // 红点：角亢兖州郑口径错位，州 id 与古国键断言会红。
        val result = Contract.lookupMansion("jiao") as AllocationResult.FromMansion
        assertEquals("yanzhou", result.regions.first().regionId)
        assertEquals(listOf("state.zheng"), result.regions.first().stateKeys)
    }

    @Test
    fun `点翼宿轸宿归属荆州楚`() {
        // 红点：翼轸荆州楚口径错位，两宿州归属断言会红。
        assertEquals("jingzhou",
            (Contract.lookupMansion("yi") as AllocationResult.FromMansion).regions.first().regionId)
        assertEquals("jingzhou",
            (Contract.lookupMansion("zhen") as AllocationResult.FromMansion).regions.first().regionId)
    }

    @Test
    fun `点兖州反查宿为角亢按宿序稳定`() {
        // 红点：州反查漏宿 / 顺序非宿序，宿 id 列表断言会红。
        val result = Contract.lookupRegion("yanzhou") as AllocationResult.FromRegion
        assertEquals(listOf("jiao", "kang"), result.mansions.map { it.mansionId })
    }

    @Test
    fun `雍州命中宿反向挂载列表同为井鬼`() {
        // 红点：州命中宿的反向挂载表漏宿 / 顺序错，linkedMansionIds 断言会红。
        val result = Contract.lookupMansion("jing") as AllocationResult.FromMansion
        assertEquals(listOf("jing", "gui"), result.regions.first().linkedMansionIds)
    }

    @Test
    fun `未知宿id落UnknownMansion分支不抛异常`() {
        // 红点：未知宿被静默兜底成空州列表或抛异常，分支类型断言会红。
        val result = Contract.lookupMansion("not-a-mansion")
        assertTrue(result is AllocationResult.UnknownMansion)
        assertEquals("not-a-mansion", (result as AllocationResult.UnknownMansion).mansionId)
    }

    @Test
    fun `未知州id落UnknownRegion分支不抛异常`() {
        // 红点：未知州被静默兜底成空宿列表或抛异常，分支类型断言会红。
        val result = Contract.lookupRegion("not-a-region")
        assertTrue(result is AllocationResult.UnknownRegion)
        assertEquals("not-a-region", (result as AllocationResult.UnknownRegion).regionId)
    }

    @Test
    fun `空表查询落EmptyTable分支`() {
        // 红点：空表被当成空结论返回，分支类型断言会红。
        val empty = emptyList<AllocationEntry>()
        assertTrue(Contract.lookupMansion("jing", table = empty) is AllocationResult.EmptyTable)
        assertTrue(Contract.lookupRegion("yongzhou", table = empty) is AllocationResult.EmptyTable)
    }

    @Test
    fun `缺两宿落InvalidTable并带回缺失宿清单`() {
        // 红点：缺宿未自检出 / 清单缺项，分支类型与 missingMansions 断言会红。
        val broken = Contract.TABLE.filterNot { it.mansionId == "jiao" || it.mansionId == "kang" }
        val result = Contract.lookupMansion("xin", table = broken)
        assertTrue(result is AllocationResult.InvalidTable)
        val invalid = result as AllocationResult.InvalidTable
        assertEquals(listOf("jiao", "kang"), invalid.missingMansions)
    }

    @Test
    fun `州表多登记未引用州判孤儿州`() {
        // 红点：孤儿州未自检出，orphanRegions 断言会红。
        val extra = Contract.REGIONS + region("liangzhou")
        val report = Contract.audit(regions = extra)
        assertFalse(report.closed)
        assertEquals(listOf("liangzhou"), report.orphanRegions)
    }

    @Test
    fun `表内混入清单外宿id判orphanMansion`() {
        // 红点：清单外宿未自检出，orphanMansions 断言会红。
        val stray = Contract.TABLE + entry("ghost", "yongzhou")
        val report = Contract.audit(table = stray)
        assertFalse(report.closed)
        assertEquals(listOf("ghost"), report.orphanMansions)
    }

    @Test
    fun `重复映射链接判duplicatedLinks`() {
        // 红点：重复 (宿,州) 链接未检出，duplicatedLinks 断言会红。
        val dup = Contract.TABLE + entry("jing", "yongzhou")
        val report = Contract.audit(table = dup)
        assertFalse(report.closed)
        assertEquals(listOf("jing->yongzhou"), report.duplicatedLinks)
    }

    @Test
    fun `一宿对多州跨州放行带双州不放行只取主映射`() {
        // 红点：跨州裁决把异说并入主结论 / 放行时漏州，州列表断言会红。
        val multi = Contract.TABLE + entry("dou", "yongzhou", variant = true)
        val across = Contract.lookupMansion("dou", allowCrossRegion = true, table = multi)
            as AllocationResult.FromMansion
        assertEquals(listOf("yangzhou", "yongzhou"), across.regions.map { it.regionId })

        val mainOnly = Contract.lookupMansion("dou", allowCrossRegion = false, table = multi)
            as AllocationResult.FromMansion
        assertEquals(listOf("yangzhou"), mainOnly.regions.map { it.regionId })
    }

    @Test
    fun `跨州数超上限裁剪并置标记`() {
        // 红点：超限未裁剪 / 裁剪标记丢失，regions 规模与 capped 断言会红。
        val multi = Contract.TABLE + entry("dou", "yongzhou", variant = true)
        val capped = Contract.lookupMansion(
            "dou", allowCrossRegion = true, maxCrossRegion = 1, table = multi,
        ) as AllocationResult.FromMansion
        assertTrue(capped.cappedCrossRegion)
        assertEquals(1, capped.regions.size)
        assertEquals("yangzhou", capped.regions.first().regionId)
    }

    @Test
    fun `乱序注入链接输出仍按宿序稳定`() {
        // 红点：输出随入参遍历序漂移，宿序断言会红。夹具先保证 28 宿与州集合闭合。
        val closed = Contract.MANSION_IDS.filter { it != "jing" && it != "gui" }
            .map { entry(it, "yanzhou") } + listOf(entry("gui", "yongzhou"), entry("jing", "yongzhou"))
        // 夹具只挂载 yanzhou / yongzhou 两州：州表登记须与链接闭合，其余州不登记避免孤儿州自检判非法。
        val closedRegions = listOf(region("yanzhou"), region("yongzhou"))
        val result = Contract.lookupRegion("yongzhou", table = closed, regions = closedRegions)
            as AllocationResult.FromRegion
        assertEquals(listOf("jing", "gui"), result.highlight.mansionIds)
    }

    @Test
    fun `同输入连续查询结果确定一致十万次对拍`() {
        // 红点：实现读时钟 / 随机源 / 留可变状态，首尾或中段比对会红。
        var first: AllocationResult.FromMansion? = null
        for (i in 0 until 100_000) {
            val current = Contract.lookupMansion("jing") as AllocationResult.FromMansion
            if (first == null) {
                first = current
            } else {
                assertEquals(first!!.regions.map { it.regionId }, current.regions.map { it.regionId })
                assertEquals(first!!.regions.first().pulseTargetId, current.regions.first().pulseTargetId)
            }
        }
        assertEquals("yongzhou", first!!.regions.first().regionId)
    }

    @Test
    fun `视图体系透传进宿与州两类结论`() {
        // 红点：scheme 被裁断或改写，透传断言会红。
        val mansion = Contract.lookupMansion("jing", scheme = ViewScheme.CONSTELLATION)
            as AllocationResult.FromMansion
        assertEquals(ViewScheme.CONSTELLATION, mansion.scheme)
        val regionHit = Contract.lookupRegion("yongzhou", scheme = ViewScheme.CONSTELLATION)
            as AllocationResult.FromRegion
        assertEquals(ViewScheme.CONSTELLATION, regionHit.scheme)
    }

    @Test
    fun `结论文案键全部为命名空间键不含中文展示句`() {
        // 红点：结论内置中文句 / 键前缀丢失，正则断言会红。
        val mansion = Contract.lookupMansion("jing") as AllocationResult.FromMansion
        mansion.regions.forEach { hit ->
            assertTrue(hit.nameKey.matches(Regex("region\\.[a-z0-9]+\\.name")))
            hit.stateKeys.forEach { assertTrue(it.matches(Regex("state\\.[a-z0-9]+"))) }
        }
        val regionHit = Contract.lookupRegion("yongzhou") as AllocationResult.FromRegion
        regionHit.mansions.forEach { hit ->
            assertTrue(hit.nameKey.matches(Regex("mansion\\.[a-z0-9]+\\.name")))
        }
        regionHit.mansions.forEach { hit ->
            assertTrue(hit.stateKey.isEmpty() || hit.stateKey.matches(Regex("state\\.[a-z0-9]+")))
        }
    }

    @Test
    fun `州反查宿名键与归属州列表逐宿固定`() {
        // 红点：宿名键前缀错 / 归属州列表漂移，MansionHit 字段断言会红。
        val result = Contract.lookupRegion("yongzhou") as AllocationResult.FromRegion
        val jing = result.mansions.first { it.mansionId == "jing" }
        assertEquals("mansion.jing.name", jing.nameKey)
        assertEquals(listOf("yongzhou"), jing.regionIds)
        assertEquals("state.qin", jing.stateKey)
    }

    @Test
    fun `审计报告门面转发与契约直算一致`() {
        // 红点：门面转发漏参 / 口径分叉，报告字段断言会红。
        val direct = Contract.audit()
        val facade = FieldAllocationAdvisor.audit()
        assertEquals(direct.closed, facade.closed)
        assertEquals(direct.missingMansions, facade.missingMansions)
        assertEquals(direct.orphanRegions, facade.orphanRegions)
        assertEquals(direct.orphanMansions, facade.orphanMansions)
        assertEquals(direct.duplicatedLinks, facade.duplicatedLinks)
    }

    @Test
    fun `门面宿与州查询结论与契约直算同口径`() {
        // 红点：门面转发分叉，结论州 / 宿列表断言会红。
        val a = Contract.lookupMansion("jing") as AllocationResult.FromMansion
        val b = FieldAllocationAdvisor.lookupMansion("jing") as AllocationResult.FromMansion
        assertEquals(a.regions.map { it.regionId }, b.regions.map { it.regionId })
        val c = Contract.lookupRegion("yongzhou") as AllocationResult.FromRegion
        val d = FieldAllocationAdvisor.lookupRegion("yongzhou") as AllocationResult.FromRegion
        assertEquals(c.highlight.mansionIds, d.highlight.mansionIds)
    }
}
