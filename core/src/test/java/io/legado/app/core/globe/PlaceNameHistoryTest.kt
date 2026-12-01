package io.legado.app.core.globe

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * 地名沿革与古今对照单测：唯一命中、两朝代同名并列、三朝代同名并列、今名反查古称、
 * 治所迁移记录、迁徙年前后边界、年代越界、地名为空拒绝、年代 0 / 负数拒绝、重复登记并列、
 * 坐标越界拒绝、候选排序稳定、确定性、未知古名拒绝、未知今名反查拒绝、区间倒置拒绝，
 * 逐条收口到 sealed 分型。
 */
class PlaceNameHistoryTest {

    private fun entry(
        ancient: String, era: String, start: Int, end: Int, modern: String,
        lat: Double = 30.0, lng: Double = 120.0, note: String = "测试样本条目",
    ): PlaceEntry = PlaceEntry(ancient, era, start, end, modern, lat, lng, note)

    private fun resolved(r: PlaceNameResult): PlaceNameResult.Resolved {
        assertTrue("应 Resolved，实得 $r", r is PlaceNameResult.Resolved)
        return r as PlaceNameResult.Resolved
    }

    private fun ambiguous(r: PlaceNameResult): PlaceNameResult.Ambiguous {
        assertTrue("应 Ambiguous，实得 $r", r is PlaceNameResult.Ambiguous)
        return r as PlaceNameResult.Ambiguous
    }

    private fun insufficient(r: PlaceNameResult): PlaceNameResult.InsufficientData {
        assertTrue("应 InsufficientData，实得 $r", r is PlaceNameResult.InsufficientData)
        return r as PlaceNameResult.InsufficientData
    }

    private fun assertNear(actual: Double, expected: Double, eps: Double = 1e-9) {
        assertTrue("期望 $expected，实得 $actual", abs(actual - expected) < eps)
    }

    @Test
    fun `resolve unique hit returns modern name and coord`() {
        val result = resolved(PlaceNameHistory.resolve("长安", 700))

        assertEquals("西安", result.modernName)
        assertEquals("汉至唐", result.era)
        assertNear(34.3416, result.coord.lat)
        assertNear(108.9398, result.coord.lng)
    }

    @Test
    fun `two dynasty same name listed in parallel with eras`() {
        val entries = listOf(
            entry("彭城", "楚汉", 200, 400, "甲地", lat = 30.1, lng = 120.1),
            entry("彭城", "两汉", 300, 500, "乙地", lat = 31.1, lng = 121.1),
        )

        val result = ambiguous(PlaceNameHistory.resolve("彭城", 350, entries))

        assertEquals(2, result.candidates.size)
        assertEquals(AmbiguityReason.CONTEMPORARY_SAME_NAME, result.reason)
        assertEquals(setOf("甲地", "乙地"), result.candidates.map { it.modernName }.toSet())
    }

    @Test
    fun `three dynasty same name listed in parallel`() {
        val entries = listOf(
            entry("蓼城", "甲代", 100, 400, "甲地", lat = 30.1, lng = 120.1),
            entry("蓼城", "乙代", 200, 500, "乙地", lat = 31.1, lng = 121.1),
            entry("蓼城", "丙代", 300, 600, "丙地", lat = 32.1, lng = 122.1),
        )

        val result = ambiguous(PlaceNameHistory.resolve("蓼城", 350, entries))

        assertEquals(3, result.candidates.size)
        assertEquals(3, result.candidates.map { it.era }.toSet().size)
    }

    @Test
    fun `reverse lookup returns all ancient aliases of modern name`() {
        val result = PlaceNameHistory.reverse("南京")

        assertTrue("应 Aliases，实得 $result", result is PlaceReverseResult.Aliases)
        val aliases = (result as PlaceReverseResult.Aliases).matches
        assertEquals(3, aliases.size)
        assertEquals(setOf("建邺", "建康", "金陵"), aliases.map { it.ancientName }.toSet())
        assertTrue(aliases.all { it.modernName == "南京" })
    }

    @Test
    fun `migration record carries old new coords and move year`() {
        val result = PlaceNameHistory.migrationOf("会稽")

        assertTrue("应 Migrated，实得 $result", result is PlaceNameResult.Migrated)
        val migrated = result as PlaceNameResult.Migrated
        assertEquals(25, migrated.moveYear)
        assertNear(31.2989, migrated.from.lat)
        assertNear(120.5853, migrated.from.lng)
        assertNear(30.0303, migrated.to.lat)
        assertNear(120.5802, migrated.to.lng)
    }

    @Test
    fun `seat at migration boundary picks old before and new at move year`() {
        val entries = listOf(entry("琅琊", "东汉至晋", 200, 500, "临沂", lat = 35.1, lng = 118.3))
        val migrations = listOf(
            SeatMigration(
                ancientName = "琅琊",
                from = PlaceCoord(lat = 35.7, lng = 118.5),
                to = PlaceCoord(lat = 35.1, lng = 118.3),
                moveYear = 300,
                note = "测试迁移样本",
            ),
        )

        // 迁徙前一年：落迁出坐标；迁徙年当年（含端点）：落迁入坐标。
        val before = resolved(PlaceNameHistory.seatAt("琅琊", 299, entries, migrations))
        assertNear(35.7, before.coord.lat)
        assertNear(118.5, before.coord.lng)
        val atYear = resolved(PlaceNameHistory.seatAt("琅琊", 300, entries, migrations))
        assertNear(35.1, atYear.coord.lat)
        assertNear(118.3, atYear.coord.lng)
    }

    @Test
    fun `year outside registered range rejected`() {
        val result = insufficient(PlaceNameHistory.resolve("北平", 1900))

        assertEquals(PlaceInsufficientReason.YEAR_OUT_OF_RANGE, result.reason)
        assertTrue(result.detail.contains("1900"))
    }

    @Test
    fun `blank ancient name rejected`() {
        val result = insufficient(PlaceNameHistory.resolve("   ", 700))
        assertEquals(PlaceInsufficientReason.NAME_BLANK, result.reason)
    }

    @Test
    fun `year zero and negative rejected`() {
        val zero = insufficient(PlaceNameHistory.resolve("长安", 0))
        assertEquals(PlaceInsufficientReason.YEAR_NON_POSITIVE, zero.reason)
        val negative = insufficient(PlaceNameHistory.resolve("长安", -5))
        assertEquals(PlaceInsufficientReason.YEAR_NON_POSITIVE, negative.reason)
    }

    @Test
    fun `duplicate registration listed in parallel`() {
        val duplicated = entry("同名", "甲代", 200, 400, "甲地")
        val entries = listOf(duplicated, duplicated.copy(note = "重复登记的副本"))

        val result = ambiguous(PlaceNameHistory.resolve("同名", 300, entries))

        assertEquals(AmbiguityReason.DUPLICATE_REGISTRATION, result.reason)
        assertEquals(2, result.candidates.size)
    }

    @Test
    fun `coord out of range rejected`() {
        val entries = listOf(entry("越界", "甲代", 200, 400, "甲地", lat = 95.0, lng = 120.0))
        val result = insufficient(PlaceNameHistory.resolve("越界", 300, entries))
        assertEquals(PlaceInsufficientReason.COORD_OUT_OF_RANGE, result.reason)
    }

    @Test
    fun `candidate order stable across repeated calls`() {
        val entries = listOf(
            entry("蓼城", "丙代", 300, 600, "丙地", lat = 32.1, lng = 122.1),
            entry("蓼城", "乙代", 200, 500, "乙地", lat = 31.1, lng = 121.1),
            entry("蓼城", "甲代", 100, 400, "甲地", lat = 30.1, lng = 120.1),
        )

        val first = ambiguous(PlaceNameHistory.resolve("蓼城", 350, entries)).candidates
        val second = ambiguous(PlaceNameHistory.resolve("蓼城", 350, entries)).candidates

        assertEquals(first, second)
        assertEquals("甲代", first.first().era)
        assertEquals("丙代", first.last().era)
    }

    @Test
    fun `resolve result deterministic bitwise on repeated calls`() {
        assertEquals(PlaceNameHistory.resolve("长安", 700), PlaceNameHistory.resolve("长安", 700))
    }

    @Test
    fun `unknown ancient name rejected`() {
        val result = insufficient(PlaceNameHistory.resolve("大梁", 350))
        assertEquals(PlaceInsufficientReason.NAME_UNKNOWN, result.reason)
    }

    @Test
    fun `reverse unknown modern name rejected`() {
        val result = PlaceNameHistory.reverse("铁岭")
        assertTrue("应 InsufficientData，实得 $result", result is PlaceReverseResult.InsufficientData)
        assertEquals(
            PlaceInsufficientReason.MODERN_NAME_UNKNOWN,
            (result as PlaceReverseResult.InsufficientData).reason,
        )
    }

    @Test
    fun `blank modern name rejected in reverse lookup`() {
        val result = PlaceNameHistory.reverse("")
        assertTrue("应 InsufficientData，实得 $result", result is PlaceReverseResult.InsufficientData)
        assertEquals(
            PlaceInsufficientReason.MODERN_NAME_BLANK,
            (result as PlaceReverseResult.InsufficientData).reason,
        )
    }

    @Test
    fun `inverted year range rejected`() {
        val entries = listOf(entry("倒置", "甲代", 400, 200, "甲地"))
        val result = insufficient(PlaceNameHistory.resolve("倒置", 300, entries))
        assertEquals(PlaceInsufficientReason.RANGE_INVALID, result.reason)
    }
}
