package io.legado.app.core.sky.catalog

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 星官目录天球视图单测：星官清单 / 成员清单 / 成员星点解析、坏 starId 跳过并计数、
 * 反查所属星官、缺件降级、一星入多官。断言落到代码、条数与跳过计数，禁空断言。
 */
class AsterismCatalogSkyTest {

    private val starsCsv = """
        id,tychoId,raDeg,decDeg,magVt,bayer,flamsteed,hip,hd,colorBv,spectralType,distanceLy,constellation
        1001,,10.0,20.0,2.00,,,1001,,,,,,Ori
        1002,,100.0,-30.0,3.00,,,1002,,,,,,Cru
        1003,,270.0,80.0,1.50,,,1003,,,,,,Umi
    """.trimIndent()

    private val asterismsCsv = """
        code,name,parentGroup,source
        bei,北斗,三垣,x
        nan,南十字,南方朱雀七宿,x
    """.trimIndent()

    /** 成员表：nan 的 999999 指向不存在的星，属坏 starId，必须跳过并计数。 */
    private val membersCsv = """
        asterismId,memberIndex,starId,linkToNext,source,confidence
        bei,1,1003,1,x,high
        bei,2,1001,0,x,medium
        nan,1,1002,1,x,high
        nan,2,999999,0,x,medium
    """.trimIndent()

    private fun catalog(): StarCatalog = StarCatalog.fromText(starsCsv, null)

    private fun sky(): AsterismCatalogSky =
        AsterismCatalogSky.fromText(asterismsCsv, membersCsv, catalog())

    @Test
    fun `lists asterisms members and resolved stars`() {
        val sky = sky()
        assertEquals(2, sky.asterismCount)
        assertEquals(4, sky.memberCount)

        val asterisms = sky.asterismsOf(catalog())
        assertEquals(listOf("bei", "nan"), asterisms.map { it.code })
        assertEquals("北斗", asterisms.first { it.code == "bei" }.name)

        val beiMembers = sky.membersOf("bei")
        assertEquals(listOf(1, 2), beiMembers.map { it.memberIndex })
        assertEquals(listOf("1003", "1001"), beiMembers.map { it.starId })

        val beiStars = sky.starsOf("bei")
        assertEquals(listOf("1001", "1003"), beiStars.map { it.id }.sorted())
        assertEquals(2, sky.resolvedCount("bei"))

        val nanStars = sky.starsOf("nan")
        assertEquals(listOf("1002"), nanStars.map { it.id })
        assertEquals(1, sky.resolvedCount("nan"))
    }

    @Test
    fun `bad star ids are skipped and counted without throwing`() {
        val sky = sky()
        assertEquals(1, sky.skippedCount)
        assertEquals(listOf("999999"), sky.skippedStarIds)
        // 坏成员记录仍在 membersOf 内（位次 / 置信度不丢），但不进 starsOf。
        assertTrue(sky.membersOf("nan").any { it.starId == "999999" })
        assertTrue(sky.starsOf("nan").none { it.id == "999999" })
    }

    @Test
    fun `reverse lookup maps star to asterisms`() {
        val sky = sky()
        assertEquals(listOf("bei"), sky.asterismsOfStar("1003"))
        assertEquals(listOf("bei"), sky.asterismsOfStar("1001"))
        assertEquals(listOf("nan"), sky.asterismsOfStar("1002"))
        assertTrue(sky.asterismsOfStar("999999").isEmpty())
        assertTrue(sky.asterismsOfStar("no-such").isEmpty())
    }

    @Test
    fun `one star may join multiple asterisms`() {
        val members = """
            asterismId,memberIndex,starId,linkToNext,source,confidence
            a,1,1001,0,x,high
            b,1,1001,0,x,high
        """.trimIndent()
        val asterisms = """
            code,name,parentGroup,source
            a,甲,三垣,x
            b,乙,三垣,x
        """.trimIndent()
        val sky = AsterismCatalogSky.fromText(asterisms, members, catalog())
        assertEquals(listOf("a", "b"), sky.asterismsOfStar("1001"))
    }

    @Test
    fun `missing asset files degrade to empty without throwing`() {
        val emptySky = AsterismCatalogSky.fromText(null, null, catalog())
        assertEquals(0, emptySky.asterismCount)
        assertEquals(0, emptySky.memberCount)
        assertTrue(emptySky.asterismsOf(catalog()).isEmpty())
        assertTrue(emptySky.membersOf("bei").isEmpty())
        assertTrue(emptySky.starsOf("bei").isEmpty())
        assertEquals(0, emptySky.skippedCount)
        assertTrue(emptySky.skippedStarIds.isEmpty())
    }

    @Test
    fun `missing star catalog marks every member as skipped`() {
        val emptyStars = StarCatalog.empty()
        val sky = AsterismCatalogSky.fromText(asterismsCsv, membersCsv, emptyStars)
        assertEquals(4, sky.skippedCount)
        assertEquals(4, sky.starsOf("bei").size + sky.starsOf("nan").size)
        assertTrue(sky.starsOf("bei").isEmpty())
        assertTrue(sky.starsOf("nan").isEmpty())
    }

    @Test
    fun `unknown asterism id returns empty collections`() {
        val sky = sky()
        assertTrue(sky.membersOf("no-such").isEmpty())
        assertTrue(sky.starsOf("no-such").isEmpty())
        assertEquals(0, sky.resolvedCount("no-such"))
    }

    @Test
    fun `member link flag and confidence are preserved`() {
        val sky = sky()
        val first = sky.membersOf("bei").first()
        assertEquals(true, first.linkToNext)
        assertEquals("high", first.confidence)
        val second = sky.membersOf("bei")[1]
        assertEquals(false, second.linkToNext)
        assertEquals("medium", second.confidence)
    }

    @Test
    fun `asterism parent group and source are carried through`() {
        val sky = sky()
        val nan = sky.asterismsOf(catalog()).first { it.code == "nan" }
        assertEquals("南方朱雀七宿", nan.parentGroup)
        assertEquals("x", nan.source)
    }

    @Test
    fun `asterisms are sorted by code`() {
        val rows = """
            code,name,parentGroup,source
            zeta,丁,三垣,x
            alpha,甲,三垣,x
            muo,丙,三垣,x
            beta,乙,三垣,x
        """.trimIndent()
        val sky = AsterismCatalogSky.fromText(rows, null, catalog())
        assertEquals(listOf("alpha", "beta", "muo", "zeta"),
            sky.asterismsOf(catalog()).map { it.code })
    }

    @Test
    fun `members are ordered by member index`() {
        val members = """
            asterismId,memberIndex,starId,linkToNext,source,confidence
            a,3,1001,0,x,high
            a,1,1003,0,x,high
            a,2,1002,0,x,high
        """.trimIndent()
        val asterisms = """
            code,name,parentGroup,source
            a,甲,三垣,x
        """.trimIndent()
        val sky = AsterismCatalogSky.fromText(asterisms, members, catalog())
        assertEquals(listOf(1, 2, 3), sky.membersOf("a").map { it.memberIndex })
    }

    @Test
    fun `malformed csv rows are counted without throwing`() {
        // 末行列数不符：进坏行清单，不影响其余行解析。
        val dirtyMembers = """
            asterismId,memberIndex,starId,linkToNext,source,confidence
            a,1,1001,0,x,high
            a,2,1002,0
        """.trimIndent()
        val dirtyAsterisms = """
            code,name,parentGroup,source
            a,甲,三垣,x
        """.trimIndent()
        val sky = AsterismCatalogSky.fromText(dirtyAsterisms, dirtyMembers, catalog())
        assertEquals(1, sky.memberCount)
        assertTrue(sky.starsOf("a").any { it.id == "1001" })
    }
}
