package io.legado.app.core.a2.mansion2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * mansion2 三件（Zone / Group / MansionStats）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：宿度累计落区间；总和偏差 >0.5 标 drift 按比例归一；
 * 负数 / 非有限度数取 0 计 invalid；四象归类，未知宿名入 UNKNOWN；重复宿名留首条标 dup；
 * 画像计数、各象宿数与平均宿度对账。每条用例标注「改坏哪条规则会让它红」。
 */
class Mansion2Test {

    /** 正常：宿度合计恰为古周天，不触发漂移，区间从 0 累计到 365.25。 */
    @Test
    fun normalSumWithinToleranceNoDrift() {
        val result = Zone.divide(listOf("角" to 180.0, "亢" to 185.25))
        assertFalse(result.drift)
        assertEquals(0, result.invalidCount)
        assertEquals(2, result.zones.size)
        assertEquals(0.0, result.zones[0].start, 1e-12)
        assertEquals(180.0, result.zones[0].end, 1e-12)
        assertEquals(365.25, result.totalDegrees, 1e-12)
    }

    /** 边界：总和偏离满圈超 0.5 标 drift，各宿按比例归一，归一后总度回 365.25。 */
    @Test
    fun driftNormalizesProportionally() {
        val result = Zone.divide(listOf("甲" to 200.0, "乙" to 200.0))
        assertTrue(result.drift)
        val factor = Zone.CIRCLE_DEG / 400.0
        assertEquals(200.0 * factor, result.zones[0].degrees, 1e-12)
        assertEquals(Zone.CIRCLE_DEG, result.totalDegrees, 1e-9)
    }

    /** 非法：负度数取 0，计入 invalidCount，不拖垮累计区间。 */
    @Test
    fun negativeDegreeInvalidToZero() {
        val result = Zone.divide(listOf("角" to -5.0, "亢" to 30.0))
        assertEquals(1, result.invalidCount)
        assertEquals(0.0, result.zones[0].degrees, 1e-12)
        // 总和 30 偏离满圈触发 drift，按 KDoc 比例归一后总度回到 365.25。
        assertEquals(365.25, result.zones[1].end, 1e-12)
    }

    /** 非法：非有限度数取 0，计入 invalidCount。 */
    @Test
    fun nanDegreeInvalid() {
        val result = Zone.divide(listOf("角" to Double.NaN))
        assertEquals(1, result.invalidCount)
        assertTrue(result.zones[0].degrees == 0.0)
    }

    /** 正常：东方苍龙七宿全部归入 AZURE_DRAGON。 */
    @Test
    fun dragonSevenClassified() {
        val names = listOf("角", "亢", "氐", "房", "心", "尾", "箕")
        val result = Group.classify(names)
        assertEquals(0, result.unknownCount)
        result.entries.forEach { assertEquals(Symbol.AZURE_DRAGON, it.symbol) }
        assertEquals(7, result.bySymbol[Symbol.AZURE_DRAGON]?.size)
    }

    /** 正常：四象二十八宿各归七宿，UNKNOWN 桶为空。 */
    @Test
    fun fullTwentyEightBySymbol() {
        val all = listOf(
            "角", "亢", "氐", "房", "心", "尾", "箕",
            "斗", "牛", "女", "虚", "危", "室", "壁",
            "奎", "娄", "胃", "昴", "毕", "觜", "参",
            "井", "鬼", "柳", "星", "张", "翼", "轸",
        )
        val result = Group.classify(all)
        assertEquals(0, result.unknownCount)
        assertEquals(7, result.bySymbol[Symbol.AZURE_DRAGON]?.size)
        assertEquals(7, result.bySymbol[Symbol.BLACK_WARRIOR]?.size)
        assertEquals(7, result.bySymbol[Symbol.WHITE_TIGER]?.size)
        assertEquals(7, result.bySymbol[Symbol.VERMILION_BIRD]?.size)
    }

    /** 非法：查不到的宿名标 UNKNOWN，计入 unknownCount。 */
    @Test
    fun unknownMansionGoesToUnknownBucket() {
        val result = Group.classify(listOf("猎户座"))
        assertEquals(1, result.unknownCount)
        assertEquals(Symbol.UNKNOWN, result.entries[0].symbol)
        assertEquals(1, result.bySymbol[Symbol.UNKNOWN]?.size)
    }

    /** 边界：重复宿名保留首条，后续条目标 dup，dupCount 不计首条。 */
    @Test
    fun duplicateKeepsFirstAndMarksDup() {
        val result = Group.classify(listOf("角", "角", "亢"))
        assertEquals(1, result.dupCount)
        assertFalse(result.entries[0].dup)
        assertTrue(result.entries[1].dup)
        // KDoc：dup 不去重，bySymbol 保留全部条目（含重复项）。
        assertEquals(3, result.bySymbol[Symbol.AZURE_DRAGON]?.size)
    }

    /** 正常：带「宿」后缀的名称先剥后缀再归类。 */
    @Test
    fun suffixStrippedBeforeMapping() {
        val result = Group.classify(listOf("角宿", "亢宿"))
        assertEquals(0, result.unknownCount)
        assertEquals(Symbol.AZURE_DRAGON, result.entries[0].symbol)
    }

    /** 对账：分度与归类回执分别入账，各象宿数与平均宿度对账。 */
    @Test
    fun statsRecordZonesAndGroup() {
        val recorder = MansionStatsRecorder()
        recorder.recordZones(Zone.divide(listOf("角" to 180.0, "亢" to 185.25)))
        recorder.recordGroup(Group.classify(listOf("角", "亢")))
        val s = recorder.snapshot()
        assertEquals(2L, s.mansionCount)
        assertEquals(0L, s.driftCount)
        assertEquals(0L, s.dupCount)
        assertEquals(2L, s.dragonCount)
        assertEquals(182.625, s.avgDegree, 1e-9)
    }

    /** 边界：全非法 / 全零度不除零，漂移不触发，区间长度全 0。 */
    @Test
    fun zeroSumGuardNoDivide() {
        val result = Zone.divide(listOf("角" to -1.0, "亢" to Double.NaN))
        assertFalse(result.drift)
        assertEquals(2, result.invalidCount)
        assertTrue(result.zones.all { it.degrees == 0.0 })
    }

    /** 对账：空基线计数归零、均值 0；无入账宿不除零。 */
    @Test
    fun statsEmptyBaseline() {
        val recorder = MansionStatsRecorder()
        val s = recorder.snapshot()
        assertEquals(0L, s.mansionCount)
        assertEquals(0.0, s.avgDegree, 1e-12)
        assertEquals(0L, MansionStats.Empty.tigerCount)
    }
}
