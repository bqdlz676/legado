package io.legado.app.core.sky.catalog

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * 星表内存目录单测：主键 / Hipparcos / 专名三路反查、赤经分桶就近检索、
 * 缺件降级、坏行与重复主键计数、专名挂不上计数、跨 0/360 折返。断言落到具体条目与计数，禁空断言。
 */
class StarCatalogTest {

    /** 合规星表夹具：4 颗有效星，坐标覆盖赤道 / 南北高纬 / 赤经跨零点附近。 */
    private val starsCsv = """
        id,tychoId,raDeg,decDeg,magVt,bayer,flamsteed,hip,hd,colorBv,spectralType,distanceLy,constellation
        1001,,10.0,20.0,2.00,,,1001,,,,,,Ori
        1002,,100.0,-30.0,3.00,,,1002,,,,,,Cru
        1003,,270.0,80.0,1.50,,,1003,,,,,,Umi
        1004,,359.0,0.0,4.00,,,1004,,,,,,,
    """.trimIndent()

    /** 专名夹具：两颗挂得上，一颗挂不上星表。 */
    private val namesCsv = """
        starId,name,lang,source,isPrimary
        1001,Betelgeuse-like,en-iau,x,1
        1003,Polaris-like,zh-modern,x,1
        888888,Ghost Star,en-iau,x,0
    """.trimIndent()

    private fun catalog() = StarCatalog.fromText(starsCsv, namesCsv)

    @Test
    fun `loads valid rows and indexes by id hip and name`() {
        val cat = catalog()
        assertEquals(4, cat.size)
        assertTrue(cat.starsPresent)
        assertTrue(cat.namesPresent)

        val byId = cat.byId("1001")
        assertEquals("1001", byId?.id)
        assertEquals(10.0, byId?.raDeg ?: Double.NaN, 1e-9)
        assertEquals(20.0, byId?.decDeg ?: Double.NaN, 1e-9)

        val byHip = cat.byHip(1003)
        assertEquals("1003", byHip?.id)
        assertEquals(80.0, byHip?.decDeg ?: Double.NaN, 1e-9)
        assertNull(cat.byHip(99999))

        val named = cat.byName("polaris-like")
        assertEquals(1, named.size)
        assertEquals("1003", named.first().id)
        // 专名大小写 / 空白归一后仍命中。
        assertEquals(1, cat.byName("  Betelgeuse-Like ").size)
        assertTrue(cat.byName("no-such-name").isEmpty())
    }

    @Test
    fun `near filters by angular distance through ra buckets`() {
        val cat = catalog()
        // 中心 (10°, 20°) 半径 5°：只命中 1001。
        val near = cat.near(10.0, 20.0, 5.0)
        assertEquals(listOf("1001"), near.map { it.id })

        // 半径 120°：四颗全在大圆半日内。
        val wide = cat.near(10.0, 20.0, 120.0)
        assertEquals(4, wide.size)

        // 跨 0/360 折返：359° 附近的 1004 离 1° 中心只有 2° 赤经差。
        val wrap = cat.near(1.0, 0.0, 5.0)
        assertTrue(wrap.any { it.id == "1004" })

        // 非法半径 / 非有限输入返空表，不抛异常。
        assertTrue(cat.near(10.0, 20.0, 0.0).isEmpty())
        assertTrue(cat.near(10.0, 20.0, 200.0).isEmpty())
        assertTrue(cat.near(Double.NaN, 20.0, 10.0).isEmpty())
        assertTrue(cat.near(10.0, 200.0, 10.0).isEmpty())
    }

    @Test
    fun `missing asset files degrade to empty without throwing`() {
        val empty = StarCatalog.fromText(null, null)
        assertEquals(0, empty.size)
        assertFalse(empty.starsPresent)
        assertFalse(empty.namesPresent)
        assertTrue(empty.all().isEmpty())
        assertNull(empty.byId("1001"))
        assertNull(empty.byHip(1001))
        assertTrue(empty.byName("x").isEmpty())
        assertTrue(empty.near(10.0, 20.0, 10.0).isEmpty())
    }

    @Test
    fun `bad rows and duplicate ids are counted and skipped`() {
        val dirtyStars = """
            id,tychoId,raDeg,decDeg,magVt,bayer,flamsteed,hip,hd,colorBv,spectralType,distanceLy,constellation
            2001,,bad-ra,10.0,2.00,,,2001,,,,,,,
            2002,,20.0,200.0,2.00,,,2002,,,,,,,
            2003,,30.0,10.0,NaN,,,2003,,,,,,,
            ,,40.0,10.0,2.00,,,,,,,,,,
            2004,,50.0,10.0,2.00,,,2004,,,,,,,
            2004,,60.0,10.0,2.00,,,2004,,,,,,,
        """.trimIndent()
        val cat = StarCatalog.fromText(dirtyStars, null)
        // 有效行仅 2004 一颗（重复 id 保留首条）。
        assertEquals(1, cat.size)
        assertEquals(4, cat.skippedRows["stars"])
        assertEquals(1, cat.skippedRows["duplicateId"])
    }

    @Test
    fun `unmatched names are counted without crashing`() {
        val cat = catalog()
        // 888888 挂不上星表：计入 namesUnmatched，不出现在任何条目专名里。
        assertEquals(1, cat.skippedRows["namesUnmatched"])
        assertTrue(cat.byName("Ghost Star").isEmpty())
        val withNames = cat.byId("1001")
        assertEquals(1, withNames?.names?.size)
        assertEquals(true, withNames?.names?.first()?.isPrimary)
    }

    @Test
    fun `entries are deterministic across repeated construction`() {
        val first = catalog().all().map { it.id }
        val second = catalog().all().map { it.id }
        assertEquals(first, second)
        assertTrue(abs(first.size - 4) < 1)
    }

    @Test
    fun `secondary fields are parsed and kept on the entry`() {
        val entry = catalog().byId("1001")!!
        assertNear(2.0, entry.magnitude, 1e-9)
        assertEquals("Ori", entry.constellation)
        assertNull(entry.colorBv)
        assertNull(entry.distanceLy)
        assertNull(entry.spectralType)

        val richStars = """
            id,tychoId,raDeg,decDeg,magVt,bayer,flamsteed,hip,hd,colorBv,spectralType,distanceLy,constellation
            3001,,15.0,-5.0,0.50,Alp,1,3001,12345,0.123,G2V,42.56,And
        """.trimIndent()
        val rich = StarCatalog.fromText(richStars, null).byId("3001")!!
        assertNear(0.123, rich.colorBv ?: Double.NaN, 1e-9)
        assertNear(42.56, rich.distanceLy ?: Double.NaN, 1e-9)
        assertEquals("G2V", rich.spectralType)
        assertEquals("Alp", rich.bayer)
        assertEquals("1", rich.flamsteed)
        assertEquals("12345", rich.hd)
    }

    @Test
    fun `star without hip is excluded from hip index`() {
        val noHip = """
            id,tychoId,raDeg,decDeg,magVt,bayer,flamsteed,hip,hd,colorBv,spectralType,distanceLy,constellation
            4001,,20.0,10.0,3.00,,,,,,,,,,
        """.trimIndent()
        val cat = StarCatalog.fromText(noHip, null)
        assertEquals(1, cat.size)
        assertNull(cat.byHip(4001))
        assertNotNull(cat.byId("4001"))
    }

    @Test
    fun `negative ra is wrapped and out of range dec is skipped`() {
        val rows = """
            id,tychoId,raDeg,decDeg,magVt,bayer,flamsteed,hip,hd,colorBv,spectralType,distanceLy,constellation
            5001,,-10.0,10.0,2.00,,,5001,,,,,,,
            5002,,20.0,95.0,2.00,,,5002,,,,,,,
            5003,,20.0,-95.0,2.00,,,5003,,,,,,,
        """.trimIndent()
        val cat = StarCatalog.fromText(rows, null)
        assertEquals(1, cat.size)
        val wrapped = cat.byId("5001")!!
        assertNear(350.0, wrapped.raDeg, 1e-9)
        assertEquals(2, cat.skippedRows["stars"])
    }

    @Test
    fun `same name across multiple stars returns a list`() {
        val rows = """
            id,tychoId,raDeg,decDeg,magVt,bayer,flamsteed,hip,hd,colorBv,spectralType,distanceLy,constellation
            6001,,10.0,10.0,2.00,,,6001,,,,,,,
            6002,,20.0,-10.0,3.00,,,6002,,,,,,,
        """.trimIndent()
        val names = """
            starId,name,lang,source,isPrimary
            6001,Dual,en-iau,x,1
            6002,Dual,en-iau,x,0
        """.trimIndent()
        val cat = StarCatalog.fromText(rows, names)
        val dual = cat.byName("Dual")
        assertEquals(2, dual.size)
        assertEquals(listOf("6001", "6002"), dual.map { it.id }.sorted())
    }

    @Test
    fun `radius one eighty returns the whole catalog`() {
        val cat = catalog()
        assertEquals(cat.size, cat.near(0.0, 0.0, 180.0).size)
    }

    private fun assertNotNull(value: Any?) = assertTrue("不应为 null", value != null)

    private fun assertNear(actual: Double, expected: Double, eps: Double) {
        assertTrue("期望 $expected，实得 $actual", abs(actual - expected) < eps)
    }
}
