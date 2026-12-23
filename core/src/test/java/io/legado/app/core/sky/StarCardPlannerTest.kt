package io.legado.app.core.sky

import io.legado.app.core.sky.StarCardPlannerContract.BodyRowKey
import io.legado.app.core.sky.StarCardPlannerContract.CardInput
import io.legado.app.core.sky.StarCardPlannerContract.Contract
import io.legado.app.core.sky.StarCardPlannerContract.FilteredTrail
import io.legado.app.core.sky.StarCardPlannerContract.FontSizeTier
import io.legado.app.core.sky.StarCardPlannerContract.NameSlot
import io.legado.app.core.sky.StarCardPlannerContract.NameWrapTier
import io.legado.app.core.sky.StarCardPlannerContract.SheetStatus
import io.legado.app.core.sky.StarCardPlannerContract.StarCardResult
import io.legado.app.core.sky.StarCardPlannerContract.ViewMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [StarCardPlannerContract] 星卡三名字段与距离行裁决单测（纯 JVM，只用 org.junit）。
 * 断言回源：三槽固定序、有则显示、无距离整行不显示、模式切换无残留、折叠 3 行不丢行、
 * 超长名折行不丢字、状态六档互斥、纯函数同输入同输出。
 */
class StarCardPlannerTest {

    /** 完整路径夹具：三槽齐全、距离有效、一条别名、中字号、星官模式、未展开。 */
    private fun input(
        starId: String = "star-betelgeuse",
        chineseName: String? = "参宿四",
        westernName: String? = "Betelgeuse",
        mansionName: String? = "参宿",
        constellationName: String? = "Orion",
        magnitude: Double? = 0.42,
        distanceLy: Double? = 548.0,
        aliases: List<String> = listOf("猎户座 α"),
        mode: ViewMode = ViewMode.MANSION,
        expanded: Boolean = false,
        tier: FontSizeTier? = FontSizeTier.MEDIUM,
        screenWidthPx: Int = 360,
    ): CardInput = CardInput(
        starId = starId, chineseName = chineseName, westernName = westernName,
        mansionName = mansionName, constellationName = constellationName,
        magnitude = magnitude, distanceLy = distanceLy, aliases = aliases,
        mode = mode, expanded = expanded, fontSizeTier = tier, screenWidthPx = screenWidthPx,
    )

    private fun complete(result: StarCardResult): StarCardResult {
        assertTrue("期望 COMPLETE，实得 ${result.status}", result.status == SheetStatus.COMPLETE)
        return result
    }

    private fun nameOf(result: StarCardResult, slot: NameSlot) =
        result.names.first { it.slot == slot }

    @Test
    fun `完整路径三槽可见距离行可见状态完整`() {
        val result = complete(Contract.plan(input()))
        assertTrue(nameOf(result, NameSlot.CHINESE).visible)
        assertTrue(nameOf(result, NameSlot.WESTERN).visible)
        assertTrue(nameOf(result, NameSlot.GROUP).visible)
        assertTrue(result.distanceRow.visible)
        assertEquals(548.0, result.distanceRow.distanceLy!!, 0.0)
        assertTrue(result.missingFields.isEmpty())
    }

    @Test
    fun `三槽键序固定为中文西名组别`() {
        val result = complete(Contract.plan(input()))
        assertEquals(
            listOf(Contract.KEY_CHINESE, Contract.KEY_WESTERN, Contract.KEY_GROUP_MANSION),
            result.names.map { it.key },
        )
        assertEquals(NameSlot.CHINESE, result.names[0].slot)
        assertEquals(NameSlot.WESTERN, result.names[1].slot)
        assertEquals(NameSlot.GROUP, result.names[2].slot)
    }

    @Test
    fun `仅中文名时西名组别隐藏落缺西名降级`() {
        val result = Contract.plan(
            input(westernName = null, mansionName = null, constellationName = null),
        )
        assertEquals(SheetStatus.MISSING_WESTERN, result.status)
        assertTrue(nameOf(result, NameSlot.CHINESE).visible)
        assertFalse(nameOf(result, NameSlot.WESTERN).visible)
        assertFalse(nameOf(result, NameSlot.GROUP).visible)
        assertTrue(nameOf(result, NameSlot.WESTERN).text.isEmpty())
        assertTrue(result.missingFields.contains(Contract.FIELD_WESTERN))
    }

    @Test
    fun `仅西名时组别隐藏落缺组别降级`() {
        val result = Contract.plan(
            input(chineseName = null, mansionName = null, constellationName = null),
        )
        assertEquals(SheetStatus.MISSING_GROUP, result.status)
        assertTrue(nameOf(result, NameSlot.WESTERN).visible)
        assertFalse(nameOf(result, NameSlot.CHINESE).visible)
        assertFalse(nameOf(result, NameSlot.GROUP).visible)
    }

    @Test
    fun `三名字段全空落空数据兜底`() {
        val result = Contract.plan(
            input(
                chineseName = null, westernName = null,
                mansionName = null, constellationName = null,
            ),
        )
        assertEquals(SheetStatus.EMPTY_DATA, result.status)
        assertTrue(result.names.all { !it.visible })
    }

    @Test
    fun `距离为null距离行不显示落无距离精简`() {
        val result = Contract.plan(input(distanceLy = null))
        assertEquals(SheetStatus.NO_DISTANCE, result.status)
        assertFalse(result.distanceRow.visible)
        assertEquals(null, result.distanceRow.distanceLy)
        assertTrue(result.missingFields.contains(Contract.FIELD_DISTANCE))
    }

    @Test
    fun `距离为零负值与非有限同样隐藏并留痕`() {
        listOf(0.0, -1.0, Double.NaN, Double.POSITIVE_INFINITY).forEach { bad ->
            val result = Contract.plan(input(distanceLy = bad))
            assertFalse("距离 $bad 应隐藏", result.distanceRow.visible)
            assertTrue(result.trail.any { it.code == Contract.TRAIL_DISTANCE_INVALID })
        }
    }

    @Test
    fun `四十字星名给出折行档且不丢字`() {
        val longName = "星".repeat(40)
        val result = Contract.plan(input(chineseName = longName))
        val chinese = nameOf(result, NameSlot.CHINESE)
        assertTrue(chinese.visible)
        assertEquals(40, chinese.text.length)
        assertTrue(chinese.wrap == NameWrapTier.SINGLE_LINE ||
            chinese.wrap == NameWrapTier.TWO_LINE ||
            chinese.wrap == NameWrapTier.MULTI_LINE)
        assertFalse(result.status == SheetStatus.LONG_NAME)
    }

    @Test
    fun `四十一字星名落超长折行状态与多行档`() {
        val longName = "星".repeat(41)
        val result = Contract.plan(input(chineseName = longName))
        assertEquals(SheetStatus.LONG_NAME, result.status)
        assertEquals(NameWrapTier.MULTI_LINE, nameOf(result, NameSlot.CHINESE).wrap)
        assertEquals(41, nameOf(result, NameSlot.CHINESE).text.length)
    }

    @Test
    fun `星官模式组别来源取星官名`() {
        val result = complete(Contract.plan(input(mode = ViewMode.MANSION)))
        val group = nameOf(result, NameSlot.GROUP)
        assertTrue(group.visible)
        assertEquals(Contract.KEY_GROUP_MANSION, group.key)
        assertEquals(Contract.FIELD_MANSION, group.sourceField)
        assertEquals("参宿", group.text)
    }

    @Test
    fun `星座模式组别来源取星座名`() {
        val result = complete(
            Contract.plan(input(mode = ViewMode.CONSTELLATION, mansionName = "参宿")),
        )
        val group = nameOf(result, NameSlot.GROUP)
        assertTrue(group.visible)
        assertEquals(Contract.KEY_GROUP_CONSTELLATION, group.key)
        assertEquals(Contract.FIELD_CONSTELLATION, group.sourceField)
        assertEquals("Orion", group.text)
    }

    @Test
    fun `模式切换不残留另一模式字段`() {
        val onlyMansion = Contract.plan(
            input(mode = ViewMode.CONSTELLATION, constellationName = null),
        )
        assertFalse(nameOf(onlyMansion, NameSlot.GROUP).visible)
        assertEquals(Contract.KEY_GROUP_CONSTELLATION, nameOf(onlyMansion, NameSlot.GROUP).key)

        val onlyConstellation = Contract.plan(
            input(mode = ViewMode.MANSION, mansionName = null),
        )
        assertFalse(nameOf(onlyConstellation, NameSlot.GROUP).visible)
        assertEquals(Contract.KEY_GROUP_MANSION, nameOf(onlyConstellation, NameSlot.GROUP).key)
    }

    @Test
    fun `折叠态正文截断三行可展开`() {
        val result = Contract.plan(input(aliases = listOf("甲", "乙", "丙", "丁", "戊")))
        // 星等行 1 + 别名 5 = 6 正文行。
        assertEquals(6, result.bodyRows.size)
        assertEquals(Contract.COLLAPSED_CAP_MEDIUM, result.fold.capacity)
        assertEquals(3, result.fold.visibleRowCount)
        assertEquals(3, result.fold.overflowRowCount)
        assertTrue(result.fold.expandable)
        assertFalse(result.bodyRows[2].collapsed)
        assertTrue(result.bodyRows[3].collapsed)
        assertTrue(result.bodyRows[4].collapsed)
        assertTrue(result.bodyRows[5].collapsed)
    }

    @Test
    fun `展开态正文全部可见不丢行`() {
        val result = Contract.plan(
            input(aliases = listOf("甲", "乙", "丙", "丁", "戊"), expanded = true),
        )
        // 星等行 1 + 别名 5 = 6 正文行，展开态全可见不丢行。
        assertEquals(6, result.bodyRows.size)
        assertEquals(6, result.fold.visibleRowCount)
        assertTrue(result.bodyRows.all { !it.collapsed })
    }

    @Test
    fun `空白别名过滤留痕不出空行`() {
        val result = Contract.plan(input(aliases = listOf("  ", "参宿一")))
        assertEquals(1, result.bodyRows.count { it.key == BodyRowKey.ALIAS })
        assertTrue(result.trail.any { it.code == Contract.TRAIL_ALIAS_BLANK })
        assertTrue(result.bodyRows.all { it.labelKey.isNotEmpty() })
    }

    @Test
    fun `字号档为空兜底中字号容量三行`() {
        val result = Contract.plan(input(tier = null))
        assertEquals(Contract.COLLAPSED_CAP_MEDIUM, result.fold.capacity)
        assertTrue(result.trail.any { it.code == Contract.TRAIL_TIER_FALLBACK })
    }

    @Test
    fun `屏宽为零折行兜底留痕不抛异常`() {
        val result = Contract.plan(input(screenWidthPx = 0))
        assertTrue(result.trail.any { it.code == Contract.TRAIL_WIDTH_INVALID })
        assertTrue(result.names.all {
            it.wrap == NameWrapTier.SINGLE_LINE ||
                it.wrap == NameWrapTier.TWO_LINE ||
                it.wrap == NameWrapTier.MULTI_LINE
        })
    }

    @Test
    fun `同名不同星身份回显互不串`() {
        val first = Contract.plan(input(starId = "star-001"))
        val second = Contract.plan(input(starId = "star-002"))
        assertEquals("star-001", first.starId)
        assertEquals("star-002", second.starId)
        assertEquals(first.copy(starId = ""), second.copy(starId = ""))
    }

    @Test
    fun `连续一万次求值结果逐序一致`() {
        val baseline = Contract.plan(input())
        repeat(10_000) { assertEquals(baseline, Contract.plan(input())) }
    }

    @Test
    fun `正文行序固定为星等在先别名在后`() {
        val result = Contract.plan(input(aliases = listOf("甲", "乙")))
        assertEquals(
            listOf(BodyRowKey.MAGNITUDE, BodyRowKey.ALIAS, BodyRowKey.ALIAS),
            result.bodyRows.map { it.key },
        )
    }

    @Test
    fun `别名顺序原样保留稳定序`() {
        val result = Contract.plan(input(aliases = listOf("丁", "甲", "戊", "乙", "丙")))
        val aliasRows = result.bodyRows.filter { it.key == BodyRowKey.ALIAS }
        // order 为全局正文行序（星等行占 0，别名从 1 起），与兄弟件 YuelingCardPlanner 口径一致。
        assertEquals(listOf(1, 2, 3, 4, 5), aliasRows.map { it.order })
        assertEquals(
            listOf(0, 1, 2, 3, 4).map { "${BodyRowKey.ALIAS.specKey}.$it" },
            aliasRows.map { it.labelKey },
        )
    }

    @Test
    fun `视星等非有限不进正文并留痕`() {
        val result = Contract.plan(input(magnitude = Double.NaN))
        assertFalse(result.bodyRows.any { it.key == BodyRowKey.MAGNITUDE })
        assertTrue(result.trail.any { it.code == Contract.TRAIL_MAGNITUDE_INVALID })
    }

    @Test
    fun `无别名无星等正文为空折叠可见零行`() {
        val result = Contract.plan(input(magnitude = null, aliases = emptyList()))
        assertTrue(result.bodyRows.isEmpty())
        assertEquals(0, result.fold.visibleRowCount)
        assertFalse(result.fold.expandable)
    }

    @Test
    fun `缺失字段清单逐条可回源`() {
        val result = Contract.plan(
            input(
                westernName = null, mansionName = null,
                constellationName = null, distanceLy = null,
            ),
        )
        assertTrue(result.missingFields.contains(Contract.FIELD_WESTERN))
        assertTrue(result.missingFields.contains(Contract.FIELD_MANSION))
        assertTrue(result.missingFields.contains(Contract.FIELD_DISTANCE))
    }

    @Test
    fun `可见名字段无空串键值对`() {
        val result = Contract.plan(input(westernName = null, constellationName = null))
        result.names.filter { it.visible }.forEach {
            assertTrue(it.text.isNotEmpty())
            assertTrue(it.key.isNotEmpty())
        }
    }

    @Test
    fun `留痕条目原因码与回显齐全`() {
        val result = Contract.plan(
            input(distanceLy = 0.0, aliases = listOf(" "), magnitude = Double.NaN),
        )
        result.trail.forEach { trail: FilteredTrail ->
            assertTrue(trail.code.isNotEmpty())
            assertTrue(trail.detail.isNotEmpty())
        }
    }
}
