package io.legado.app.core.sky

import io.legado.app.core.sky.StarCatalogIndex.CatalogLayer
import io.legado.app.core.sky.StarCatalogIndex.CatalogStar
import io.legado.app.core.sky.StarCatalogIndex.IndexVerdict
import io.legado.app.core.sky.StarCatalogIndex.LayerChoice
import io.legado.app.core.sky.StarCatalogIndex.QueryVerdict
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
/**
 * 星表内存索引与金字塔层选择单测：主路径（落桶 / 桶号 / 桶内条数 / 窗口命中 / 稳定序 /
 * 层选择 / 应载行数 / 全量自校验）+ 边界（空表、单行、重复 id、赤经负折回、跨零折返、
 * 两极、星等 NaN / 负值、视场角 0 / 180、网格 0 / 1 / 超行数、非法窗口、超深回退、
 * 十万行批量、确定性）。断言落到桶号、条数、id 列表、所选层枚举与应载行数，禁空断言。
 */
class StarCatalogIndexTest {
    private fun star(
        id: String,
        ra: Double = 100.0,
        dec: Double = 20.0,
        mag: Double = 3.0,
        bv: Double? = null,
        mansion: String? = null,
    ) = CatalogStar(id, ra, dec, mag, bv, mansion)
    private fun buildIndex(stars: List<CatalogStar>, bands: Int = 12, sectors: Int = 24): CatalogIndex {
        val verdict = StarCatalogIndex.build(stars, bands, sectors)
        assertTrue("应落 Built 分支，实得 $verdict", verdict is IndexVerdict.Built)
        return (verdict as IndexVerdict.Built).index
    }
    private fun asHit(verdict: QueryVerdict): StarCatalogIndex.QueryResult {
        assertTrue("应落 Hit 分支，实得 $verdict", verdict is QueryVerdict.Hit)
        return (verdict as QueryVerdict.Hit).result
    }
    private fun decide(
        index: CatalogIndex,
        magLimit: Double,
        choice: LayerChoice = LayerChoice.AUTO,
    ): StarCatalogIndex.LayerDecision {
        val verdict = index.selectLayer(magLimit, choice)
        assertTrue("应落 Decided 分支，实得 $verdict", verdict is StarCatalogIndex.LayerVerdict.Decided)
        return (verdict as StarCatalogIndex.LayerVerdict.Decided).decision
    }
    // ─────────────────────────── 主路径 ───────────────────────────
    /** 单星入桶：建成 1 行，桶号可由坐标反查，桶内条数 1。 */
    @Test
    fun singleStarBuiltIntoOneBucket() {
        val index = buildIndex(listOf(star("vega", ra = 100.0, dec = 20.0, mag = 0.0)))
        assertEquals(1, index.totalCount)
        val bucket = index.bucketOf(100.0, 20.0)
        assertEquals(1, index.bucketSize(bucket.band, bucket.sector))
    }
    /** 已知网格（4 带 8 扇）下落桶号逐点核对：赤道星、南极星、北极星、近 360 赤经星。 */
    @Test
    fun bucketNumberMatchesKnownGrid() {
        val index = buildIndex(
            listOf(
                star("eq", ra = 100.0, dec = 20.0),
                star("south", ra = 0.0, dec = -90.0),
                star("north", ra = 359.0, dec = 90.0),
            ),
            bands = 4, sectors = 8,
        )
        assertEquals(StarCatalogIndex.BucketId(2, 2), index.bucketOf(100.0, 20.0))
        assertEquals(StarCatalogIndex.BucketId(0, 0), index.bucketOf(0.0, -90.0))
        assertEquals(StarCatalogIndex.BucketId(3, 7), index.bucketOf(359.0, 90.0))
        assertEquals(1, index.bucketSize(2, 2))
        assertEquals(1, index.bucketSize(0, 0))
        assertEquals(1, index.bucketSize(3, 7))
    }
    /** 窗口命中：同窗口三星按星等升序、同星等按 id 升序稳定排列。 */
    @Test
    fun queryEntriesSortedByMagnitudeThenId() {
        val index = buildIndex(
            listOf(
                star("c", mag = 3.0), star("a", ra = 100.5, mag = 1.0),
                star("b", ra = 99.5, mag = 1.0),
            ),
        )
        val result = asHit(index.query(100.0, 20.0, 30.0, 11.5))
        assertEquals(listOf("a", "b", "c"), result.entries.map { it.id })
        assertEquals(1.0, result.entries[0].magnitude, 1e-9)
        assertEquals(1.0, result.entries[1].magnitude, 1e-9)
        assertEquals(3.0, result.entries[2].magnitude, 1e-9)
    }
    /** 星等上限裁剪：暗于 magLimit 的星不进结果。 */
    @Test
    fun queryFiltersDimmerThanMagLimit() {
        val index = buildIndex(
            listOf(star("bright", mag = 2.0), star("dim", mag = 7.0)),
        )
        val result = asHit(index.query(100.0, 20.0, 30.0, 5.0))
        assertEquals(listOf("bright"), result.entries.map { it.id })
    }
    /** 自动选层：magLimit 3.0 落内置层，应载条数 = mag ≤ 6.5 行数。 */
    @Test
    fun autoLayerBuiltinForBrightLimit() {
        val index = buildIndex(
            listOf(star("s1", mag = 1.0), star("s2", mag = 3.0), star("s3", mag = 6.5)),
        )
        val decision = decide(index, 3.0)
        assertEquals(CatalogLayer.BUILTIN, decision.chosen)
        assertEquals(3, decision.expectedRows)
        assertFalse(decision.fallbackToBuiltin)
        assertNull(decision.fallbackReason)
    }
    /** 自动选层：magLimit 8.0 落 L9 层，应载条数 = 6.5 < mag ≤ 9 行数。 */
    @Test
    fun autoLayerL9ForMidLimit() {
        val index = buildIndex(
            listOf(star("b1", mag = 7.0), star("b2", mag = 9.0), star("b3", mag = 4.0)),
        )
        val decision = decide(index, 8.0)
        assertEquals(CatalogLayer.L9, decision.chosen)
        assertEquals(2, decision.expectedRows)
    }
    /** 自动选层：magLimit 10.0 落 L11 层，应载条数 = 9 < mag ≤ 11.5 行数。 */
    @Test
    fun autoLayerL11ForDeepLimit() {
        val index = buildIndex(
            listOf(star("d1", mag = 10.0), star("d2", mag = 11.5), star("d3", mag = 8.0)),
        )
        val decision = decide(index, 10.0)
        assertEquals(CatalogLayer.L11, decision.chosen)
        assertEquals(2, decision.expectedRows)
    }
    /** 分层计数：内置 / L9 / L11 区间边界（6.5、9、11.5 含在上界）逐条核对。 */
    @Test
    fun perLayerCountsRespectBoundaries() {
        val index = buildIndex(
            listOf(
                star("e1", mag = 6.5), star("e2", mag = 7.0), star("e3", mag = 9.0),
                star("e4", mag = 9.1), star("e5", mag = 11.5), star("e6", mag = 2.0),
            ),
        )
        assertEquals(2, index.countForLayer(CatalogLayer.BUILTIN))
        assertEquals(2, index.countForLayer(CatalogLayer.L9))
        assertEquals(2, index.countForLayer(CatalogLayer.L11))
        assertEquals(2, index.builtinFullCount)
    }
    /** 全量自校验：装载条数 == 导入日志全量 → 完整、未抽样、缺失 0。 */
    @Test
    fun fullLoadCheckCompleteWhenCountMatches() {
        val index = buildIndex(listOf(star("x1", mag = 1.0), star("x2", mag = 5.0)))
        val check = index.checkFullLoad(2)
        assertTrue(check.isComplete)
        assertFalse(check.sampled)
        assertEquals(0, check.missingRows)
        assertEquals(2, check.loadedBuiltinRows)
        assertEquals(6.5, check.expectedCeiling, 1e-9)
    }
    /** 全量自校验：装载少于全量口径 → 判抽样、带回缺失条数，不许当全量正常。 */
    @Test
    fun fullLoadCheckDetectsSampling() {
        val index = buildIndex(listOf(star("x1", mag = 1.0)))
        val check = index.checkFullLoad(5)
        assertFalse(check.isComplete)
        assertTrue(check.sampled)
        assertEquals(4, check.missingRows)
        assertEquals(1, check.loadedBuiltinRows)
        assertEquals(5, check.expectedFullRows)
    }
    // ─────────────────────────── 边界 ───────────────────────────
    /** 空表：落 EmptyCatalog 分支，不建成索引。 */
    @Test
    fun emptyCatalogVerdictWhenNoStars() {
        val verdict = StarCatalogIndex.build(emptyList())
        assertTrue(verdict is IndexVerdict.EmptyCatalog)
    }
    /** 单行表：合法建成，总数 1。 */
    @Test
    fun singleRowTableBuilt() {
        assertEquals(1, buildIndex(listOf(star("only"))).totalCount)
    }
    /** 重复 id：保留首条，重复项进 duplicateIds 留痕，不入第二桶。 */
    @Test
    fun duplicateIdKeepsFirstOccurrence() {
        val verdict = StarCatalogIndex.build(
            listOf(star("dup", mag = 1.0), star("dup", mag = 5.0)),
        )
        assertTrue(verdict is IndexVerdict.Built)
        val built = verdict as IndexVerdict.Built
        assertEquals(1, built.index.totalCount)
        assertEquals(listOf("dup"), built.duplicateIds)
        val result = asHit(built.index.query(100.0, 20.0, 30.0, 11.5))
        assertEquals(1.0, result.entries.first().magnitude, 1e-9)
    }
    /** 赤经负值折回：-10° 折到 350°，近 355° 窗口仍能命中。 */
    @Test
    fun negativeRaWrappedIntoZeroThreeSixty() {
        val index = buildIndex(listOf(star("neg", ra = -10.0)))
        val result = asHit(index.query(355.0, 20.0, 20.0, 11.5))
        assertEquals(listOf("neg"), result.entries.map { it.id })
    }
    /** 跨零折返查询：中心 355°，350° 与 5° 两星同窗口命中，20° 星排除。 */
    @Test
    fun queryWrapsAcrossZeroLongitude() {
        val index = buildIndex(
            listOf(
                star("west", ra = 350.0), star("east", ra = 5.0), star("away", ra = 20.0),
            ),
        )
        val result = asHit(index.query(355.0, 20.0, 20.0, 11.5))
        assertEquals(listOf("east", "west"), result.entries.map { it.id }.sorted())
    }
    /** 南北极点：±90° 合法入桶，带号钳回首 / 末带，不进非法分支。 */
    @Test
    fun poleDecimalsClampedIntoPolarBands() {
        val index = buildIndex(
            listOf(star("np", ra = 10.0, dec = 90.0), star("sp", ra = 20.0, dec = -90.0)),
            bands = 4, sectors = 8,
        )
        assertEquals(StarCatalogIndex.BucketId(3, 0), index.bucketOf(10.0, 90.0))
        assertEquals(StarCatalogIndex.BucketId(0, 0), index.bucketOf(20.0, -90.0))
        assertEquals(2, index.totalCount)
    }
    /** 星等 NaN：进非法留痕，原因码 MAG_NON_FINITE，不入桶。 */
    @Test
    fun nanMagnitudeRejectedAsInvalid() {
        val verdict = StarCatalogIndex.build(listOf(star("bad", mag = Double.NaN)))
        assertTrue(verdict is IndexVerdict.EmptyCatalog)
        val empty = verdict as IndexVerdict.EmptyCatalog
        assertEquals(1, empty.invalidStars.size)
        assertEquals(StarCatalogIndex.REASON_MAG_NON_FINITE, empty.invalidStars.first().reasonCode)
    }
    /** 负星等（亮于 0）合法入内置层。 */
    @Test
    fun negativeMagnitudeAllowedInBuiltin() {
        val index = buildIndex(listOf(star("super", mag = -1.5)))
        assertEquals(1, index.countForLayer(CatalogLayer.BUILTIN))
    }
    /** 视场角 0：退化为点定位，正中星命中，邻星排除。 */
    @Test
    fun zeroFovIsPointQuery() {
        val index = buildIndex(
            listOf(star("center"), star("near", ra = 100.5)),
        )
        val result = asHit(index.query(100.0, 20.0, 0.0, 11.5))
        assertEquals(listOf("center"), result.entries.map { it.id })
    }
    /** 视场角 180：半球窗口不崩，返回 Hit。 */
    @Test
    fun fullFovWindowReturnsHit() {
        val index = buildIndex(listOf(star("a"), star("b", ra = 200.0, dec = -30.0)))
        val result = asHit(index.query(180.0, 0.0, 180.0, 11.5))
        assertEquals(2, result.entries.size)
    }
    /** 网格带数 0 / 扇区数 0：落 InvalidGrid，不建桶。 */
    @Test
    fun zeroGridCountsAreInvalid() {
        assertTrue(StarCatalogIndex.build(listOf(star("a")), decBands = 0, raSectors = 12) is IndexVerdict.InvalidGrid)
        assertTrue(StarCatalogIndex.build(listOf(star("a")), decBands = 4, raSectors = 0) is IndexVerdict.InvalidGrid)
    }
    /** 网格 1 带 1 扇合法：整球单桶。 */
    @Test
    fun singleBandSingleSectorIsLegal() {
        val index = buildIndex(listOf(star("a"), star("b")), bands = 1, sectors = 1)
        assertEquals(2, index.bucketSize(0, 0))
    }
    /** 网格数超过行数：稀疏桶合法，越界桶号查条数返回 0。 */
    @Test
    fun gridLargerThanRowsStaysSparse() {
        val index = buildIndex(listOf(star("a"), star("b")), bands = 50, sectors = 100)
        assertEquals(2, index.totalCount)
        assertEquals(0, index.bucketSize(49, 99))
    }
    /** 中心赤纬越界：落 InvalidWindow。 */
    @Test
    fun outOfRangeCenterDecIsInvalidWindow() {
        val index = buildIndex(listOf(star("a")))
        assertTrue(index.query(100.0, 95.0, 20.0, 11.5) is QueryVerdict.InvalidWindow)
    }
    /** 视场角越界（负 / >180）：落 InvalidWindow。 */
    @Test
    fun outOfRangeFovIsInvalidWindow() {
        val index = buildIndex(listOf(star("a")))
        assertTrue(index.query(100.0, 20.0, -5.0, 11.5) is QueryVerdict.InvalidWindow)
        assertTrue(index.query(100.0, 20.0, 200.0, 11.5) is QueryVerdict.InvalidWindow)
    }
    /** 目标深于 11.5 上限：回退内置层，带回退原因。 */
    @Test
    fun beyondDepthLimitFallsBackToBuiltin() {
        val index = buildIndex(listOf(star("a", mag = 1.0)))
        val decision = decide(index, 12.0)
        assertEquals(CatalogLayer.BUILTIN, decision.chosen)
        assertTrue(decision.fallbackToBuiltin)
        assertTrue(decision.fallbackReason != null)
    }
    /** 强制 L9 但索引无 L9 星：回退内置层，原因指空层。 */
    @Test
    fun forcedEmptyPyramidLayerFallsBackToBuiltin() {
        val index = buildIndex(listOf(star("a", mag = 1.0)))
        val decision = decide(index, 8.0, LayerChoice.FORCE_L9)
        assertEquals(CatalogLayer.BUILTIN, decision.chosen)
        assertTrue(decision.fallbackToBuiltin)
        assertTrue(decision.fallbackReason?.contains("L9") == true)
    }
    /** 目标星等 NaN：落 InvalidTarget，不做落层判断。 */
    @Test
    fun nonFiniteTargetMagIsInvalidTarget() {
        val index = buildIndex(listOf(star("a")))
        assertTrue(index.selectLayer(Double.NaN) is StarCatalogIndex.LayerVerdict.InvalidTarget)
    }
    /** 十万行批量：建成、总数一致、窗口查询不抛异常。 */
    @Test
    fun batchHundredThousandRowsQueryCompletes() {
        val rows = (0 until 100_000).map { i ->
            star(
                id = "s$i",
                ra = (i * 37 % 360).toDouble(),
                dec = ((i * 53 % 180) - 90).toDouble(),
                mag = 1.0 + (i % 100) / 10.0,
            )
        }
        val index = buildIndex(rows)
        assertEquals(100_000, index.totalCount)
        val result = asHit(index.query(180.0, 0.0, 30.0, 11.5))
        assertTrue(result.entries.isNotEmpty())
    }
    /** 确定性：同输入两次建索引、两次查询，id 列表逐序一致。 */
    @Test
    fun sameInputProducesSameOrderedOutput() {
        val rows = listOf(star("c", mag = 3.0), star("a", mag = 1.0), star("b", mag = 2.0))
        val r1 = asHit(buildIndex(rows).query(100.0, 20.0, 30.0, 11.5))
        val r2 = asHit(buildIndex(rows).query(100.0, 20.0, 30.0, 11.5))
        assertEquals(r1.entries.map { it.id }, r2.entries.map { it.id })
    }

    // ─────────────────────────── query 四态边界（补契约） ───────────────────────────

    /** InvalidWindow：中心赤经 NaN，有限值文案逐字匹配。 */
    @Test
    fun invalidWindowWhenCenterRaIsNaN() {
        val index = buildIndex(listOf(star("a")))
        val verdict = index.query(Double.NaN, 0.0, 10.0, 6.0)
        assertTrue(verdict is QueryVerdict.InvalidWindow)
        assertEquals(
            "窗口中心坐标与视场角必须为有限值",
            (verdict as QueryVerdict.InvalidWindow).reason,
        )
    }

    /** InvalidWindow：中心赤纬 91.0 越界，文案以「中心赤纬 91.0 越界」开头。 */
    @Test
    fun invalidWindowWhenCenterDecOutOfRange() {
        val index = buildIndex(listOf(star("a")))
        val verdict = index.query(0.0, 91.0, 10.0, 6.0)
        assertTrue(verdict is QueryVerdict.InvalidWindow)
        assertTrue(
            (verdict as QueryVerdict.InvalidWindow).reason.startsWith("中心赤纬 91.0 越界"),
        )
    }

    /** InvalidWindow：视场角 181.0 越界，文案以「视场角 181.0 越界」开头。 */
    @Test
    fun invalidWindowWhenFovOutOfRange() {
        val index = buildIndex(listOf(star("a")))
        val verdict = index.query(0.0, 0.0, 181.0, 6.0)
        assertTrue(verdict is QueryVerdict.InvalidWindow)
        assertTrue(
            (verdict as QueryVerdict.InvalidWindow).reason.startsWith("视场角 181.0 越界"),
        )
    }

    /** 正常命中：3 星小索引，10° 窗口只落中心 1 颗；命中桶 1、粗筛桶 ≥1。 */
    @Test
    fun queryHitsSingleStarWithinTenDegreeWindow() {
        val index = buildIndex(
            listOf(
                star("target", ra = 100.0, dec = 20.0, mag = 3.0),
                star("farRa", ra = 200.0, dec = 20.0, mag = 3.0),
                star("farDec", ra = 100.0, dec = 60.0, mag = 3.0),
            ),
        )
        val result = asHit(index.query(100.0, 20.0, 10.0, 6.0))
        assertEquals(1, result.entries.size)
        assertEquals("target", result.entries[0].id)
        assertTrue(result.scannedBuckets >= 1)
        assertEquals(1, result.matchedBuckets)
    }

    /** 空命中：magLimit 压到比所有星等更暗，落 Hit 空表（非 Empty 态），命中桶 0。 */
    @Test
    fun queryEmptyHitWhenMagLimitDarkerThanAllStars() {
        val index = buildIndex(
            listOf(
                star("m1", ra = 100.0, dec = 20.0, mag = 2.0),
                star("m2", ra = 101.0, dec = 20.0, mag = 3.0),
                star("m3", ra = 100.0, dec = 21.0, mag = 4.0),
            ),
        )
        val result = asHit(index.query(100.0, 20.0, 30.0, -1.0))
        assertTrue(result.entries.isEmpty())
        assertEquals(0, result.matchedBuckets)
    }

    /** 视场 0 退化：点定位不抛异常，粗筛桶 ≥1。 */
    @Test
    fun zeroFovPointQueryScansAtLeastOneBucket() {
        val index = buildIndex(listOf(star("center", ra = 100.0, dec = 20.0, mag = 3.0)))
        val result = asHit(index.query(100.0, 20.0, 0.0, 6.0))
        assertTrue(result.scannedBuckets >= 1)
    }

    // ─────────────────────────── 索引定位层边界（补契约） ───────────────────────────

    /** bucketOf 赤经折返：-10.0° 折到 350.0°，与 350.0° 落同一带同一扇（band 7 / sector 23）。 */
    @Test
    fun bucketOfWrapsNegativeRaIntoSameSector() {
        val index = buildIndex(listOf(star("anchor")))
        val negative = index.bucketOf(-10.0, 20.0)
        val wrapped = index.bucketOf(350.0, 20.0)
        assertEquals(StarCatalogIndex.BucketId(7, 23), negative)
        assertEquals(StarCatalogIndex.BucketId(7, 23), wrapped)
        assertEquals(negative.band, wrapped.band)
        assertEquals(negative.sector, wrapped.sector)
    }

    /** bucketOf 赤纬钳位：-120.0 与 -90.0 同落首带 0；120.0 与 90.0 同落末带 11。 */
    @Test
    fun bucketOfClampsOutOfRangeDecToPolarBands() {
        val index = buildIndex(listOf(star("anchor")))
        val southClamped = index.bucketOf(100.0, -120.0)
        val southPole = index.bucketOf(100.0, -90.0)
        val northClamped = index.bucketOf(100.0, 120.0)
        val northPole = index.bucketOf(100.0, 90.0)
        assertEquals(0, southClamped.band)
        assertEquals(0, southPole.band)
        assertEquals(southClamped.band, southPole.band)
        assertEquals(11, northClamped.band)
        assertEquals(11, northPole.band)
        assertEquals(northClamped.band, northPole.band)
    }

    /** bucketSize 越界：负带 / 负扇 / 超界带 / 超界扇四例全返回 0，不抛异常。 */
    @Test
    fun bucketSizeReturnsZeroForOutOfRangeBandOrSector() {
        val index = buildIndex(listOf(star("anchor")))
        assertEquals(0, index.bucketSize(-1, 0))
        assertEquals(0, index.bucketSize(0, -1))
        assertEquals(0, index.bucketSize(index.bandCount, 0))
        assertEquals(0, index.bucketSize(0, index.sectorCount))
    }

    /** countForLayer：三层各 1 颗（mag 2.0 / 7.0 / 10.0），分层计数之和 == totalCount == 3。 */
    @Test
    fun layerCountsSumToTotalCount() {
        val index = buildIndex(
            listOf(
                star("builtin", ra = 100.0, dec = 20.0, mag = 2.0),
                star("l9", ra = 101.0, dec = 20.0, mag = 7.0),
                star("l11", ra = 100.0, dec = 21.0, mag = 10.0),
            ),
        )
        val builtin = index.countForLayer(CatalogLayer.BUILTIN)
        val l9 = index.countForLayer(CatalogLayer.L9)
        val l11 = index.countForLayer(CatalogLayer.L11)
        assertEquals(1, builtin)
        assertEquals(1, l9)
        assertEquals(1, l11)
        assertEquals(3, index.totalCount)
        assertEquals(index.totalCount, builtin + l9 + l11)
    }

    // ─────────────────────────── build 入参校验与折回口径（补契约） ───────────────────────────

    /** 坐标非有限：赤经 NaN 行进 invalidStars 留痕（COORD_NON_FINITE），合法行入桶、totalCount 1。 */
    @Test
    fun nonFiniteCoordinateRejectedAsInvalidCoord() {
        val verdict = StarCatalogIndex.build(
            listOf(
                star("good", ra = 100.0, dec = 20.0, mag = 3.0),
                star("nanRa", ra = Double.NaN, dec = 20.0, mag = 3.0),
            ),
        )
        assertTrue(verdict is IndexVerdict.Built)
        val built = verdict as IndexVerdict.Built
        assertEquals(1, built.index.totalCount)
        assertEquals(1, built.invalidStars.size)
        assertEquals(StarCatalogIndex.REASON_COORD_NON_FINITE, built.invalidStars.first().reasonCode)
    }

    /** 赤纬越界：dec=-95.0 行进 invalidStars 留痕（DEC_OUT_OF_RANGE），合法行入桶、totalCount 1。 */
    @Test
    fun outOfRangeDecRejectedAsInvalidDec() {
        val verdict = StarCatalogIndex.build(
            listOf(
                star("good", ra = 100.0, dec = 20.0, mag = 3.0),
                star("farSouth", ra = 100.0, dec = -95.0, mag = 3.0),
            ),
        )
        assertTrue(verdict is IndexVerdict.Built)
        val built = verdict as IndexVerdict.Built
        assertEquals(1, built.index.totalCount)
        assertEquals(1, built.invalidStars.size)
        assertEquals(StarCatalogIndex.REASON_DEC_OUT_OF_RANGE, built.invalidStars.first().reasonCode)
    }

    /** wrapRa 折回 [0,360)：负角、超 360、零、整周四例具体值。 */
    @Test
    fun wrapRaMapsKnownAnglesToRange() {
        assertEquals(350.0, StarCatalogIndex.wrapRa(-10.0), 1e-9)
        assertEquals(10.0, StarCatalogIndex.wrapRa(370.0), 1e-9)
        assertEquals(0.0, StarCatalogIndex.wrapRa(0.0), 1e-9)
        assertEquals(0.0, StarCatalogIndex.wrapRa(360.0), 1e-9)
    }
}
