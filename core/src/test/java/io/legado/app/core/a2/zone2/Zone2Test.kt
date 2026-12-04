package io.legado.app.core.a2.zone2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * zone2 三件（Region / Assign / ZoneStats）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：时刻落晨昼暮夜四区；交界时刻归后区并标 overlap；
 * 零长区间标 zeroLen；跨区记录按占比切片落桶标 split；无法归属单列 unassigned；
 * 画像收口区间数、四项边界计数与各区占比。
 * 每条用例标注「改坏哪条规则会让它红」。
 */
class Zone2Test {

    private val hour = 60

    /** 正常：清晨时刻落晨区。 */
    @Test
    fun classifyDawnMorning() {
        assertEquals(Zone.DAWN, RegionDivider.classify(5 * hour))
        assertEquals(Zone.DAWN, RegionDivider.classify(8 * hour + 59))
    }

    /** 边界：交界时刻归后区——09:00 整落昼、17:00 整落暮、21:00 整落夜。 */
    @Test
    fun classifyBoundaryGoesToLaterZone() {
        assertEquals(Zone.DAY, RegionDivider.classify(9 * hour))
        assertEquals(Zone.DUSK, RegionDivider.classify(17 * hour))
        assertEquals(Zone.NIGHT, RegionDivider.classify(21 * hour))
    }

    /** 正常：凌晨时刻夜归夜区。 */
    @Test
    fun classifyLateNightIsNight() {
        assertEquals(Zone.NIGHT, RegionDivider.classify(3 * hour))
    }

    /** 正常：切分整日覆盖四个时段（夜被日界切成两段，区段数可为 5）。 */
    @Test
    fun divideFullDayCoversFourZones() {
        val division = RegionDivider.divide(0, RegionDivider.MINUTES_PER_DAY)
        val zones = division.regions.map { it.zone }.distinct()
        assertEquals(4, zones.size)
        assertEquals(0, division.zeroLenCount)
    }

    /** 正常：跨区记录按占比切片，标 split，两侧分钟各按长度落桶。 */
    @Test
    fun crossZoneRecordSplitsByShare() {
        val assignment = ZoneAssigner.assign(listOf(ReadRecord(8 * hour, 10 * hour)))
        assertEquals(1, assignment.splitCount)
        assertEquals(60, assignment.zoneMinutes.getValue(Zone.DAWN))
        assertEquals(60, assignment.zoneMinutes.getValue(Zone.DAY))
        assertEquals(0, assignment.unassignedCount)
    }

    /** 边界：起点正落交界，整条归后区，不标 split。 */
    @Test
    fun boundaryStartGoesToLaterZone() {
        val assignment = ZoneAssigner.assign(listOf(ReadRecord(9 * hour, 9 * hour + 30)))
        assertEquals(0, assignment.splitCount)
        assertEquals(30, assignment.zoneMinutes.getValue(Zone.DAY))
        assertEquals(0, assignment.zoneMinutes.getValue(Zone.DAWN))
    }

    /** 边界：起止相等的零长记录标 zeroLen，不计分钟。 */
    @Test
    fun zeroLengthRecordIsCountedOnly() {
        val assignment = ZoneAssigner.assign(listOf(ReadRecord(7 * hour, 7 * hour)))
        assertEquals(1, assignment.zeroLenCount)
        assertTrue(assignment.zoneMinutes.values.all { it == 0 })
    }

    /** 非法输入：终点早于起点判 unassigned，不计分钟。 */
    @Test
    fun reversedIntervalIsUnassigned() {
        val assignment = ZoneAssigner.assign(listOf(ReadRecord(10 * hour, 8 * hour)))
        assertEquals(1, assignment.unassignedCount)
        assertEquals(1, assignment.unassigned.size)
    }

    /** 非法输入：越界时刻（负起点 / 超 1440 终点）判 unassigned。 */
    @Test
    fun outOfRangeIsUnassigned() {
        val assignment = ZoneAssigner.assign(
            listOf(
                ReadRecord(-1, 8 * hour),
                ReadRecord(20 * hour, RegionDivider.MINUTES_PER_DAY + 1),
            )
        )
        assertEquals(2, assignment.unassignedCount)
    }

    /** 边界：起点落在交界上的切片标 overlap，交界瞬间被后区吸收。 */
    @Test
    fun sliceOnBoundaryMarksOverlap() {
        val division = RegionDivider.divide(9 * hour, 10 * hour)
        assertEquals(1, division.overlapCount)
        assertTrue(division.regions.first().overlap)
    }

    /** 正常：未命中的区在分钟表里补 0，上层不必判键缺失。 */
    @Test
    fun untouchedZonesAreZeroFilled() {
        val assignment = ZoneAssigner.assign(listOf(ReadRecord(6 * hour, 7 * hour)))
        assertEquals(4, assignment.zoneMinutes.size)
        assertEquals(0, assignment.zoneMinutes.getValue(Zone.DAY))
        assertEquals(0, assignment.zoneMinutes.getValue(Zone.DUSK))
        assertEquals(0, assignment.zoneMinutes.getValue(Zone.NIGHT))
    }

    /** 正常：画像占比按已归属分钟摊算，两侧各半。 */
    @Test
    fun zoneShareSplitsEqually() {
        val division = RegionDivider.divide(8 * hour, 10 * hour)
        val assignment = ZoneAssigner.assign(listOf(ReadRecord(8 * hour, 10 * hour)))
        val stats = ZoneStatsBuilder.build(division, assignment)
        assertEquals(0.5, stats.zoneShare.getValue(Zone.DAWN), 1e-9)
        assertEquals(0.5, stats.zoneShare.getValue(Zone.DAY), 1e-9)
        assertEquals(1, stats.splitCount)
    }

    /** 边界：零长切分不产生区间段。 */
    @Test
    fun zeroLengthDivisionHasNoRegions() {
        val division = RegionDivider.divide(100, 100)
        assertTrue(division.regions.isEmpty())
        assertEquals(1, division.zeroLenCount)
    }
}
