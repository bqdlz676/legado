package io.legado.app.core.host.teahorseform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

// 形制包测试：正例 / 边界（0、1、极大、NaN）/ 非法入参 / 幂等 / 空态 / 档位归属齐备。
// 断言均给固定值或确定区间，不用仅 assertNotNull 的占位断言。

class TeahorseFormHostTest {

    @Test
    fun plainAssess() {
        // 10 斤/砖 × 20 砖 = 200 斤，5 马驮，单马 40 斤，折马 2 匹，合法 PLAIN。
        val r = TeahorseFormHost.assess(FormInput(10.0, 20, 5))
        assertEquals(200.0, r.totalTea, 1e-9)
        assertEquals(40.0, r.loadPerHorse, 1e-9)
        assertEquals(2.0, r.horseEquivalent, 1e-9)
        assertEquals(FormMark.PLAIN, r.mark)
        assertEquals(FormCode.OK, r.code)
        assertEquals(LoadBand.LIGHT, r.band)
    }

    @Test
    fun totalTeaMultiplication() {
        // 总茶量只由单砖重与砖数相乘，驮马数不参与总量核算。
        assertEquals(60.0, TeahorseFormHost.totalTeaOf(5.0, 12), 1e-9)
    }

    @Test
    fun loadRatioPlain() {
        // 120 斤 / 6 马 = 20 斤每马；马数为正才做除法。
        assertEquals(20.0, TeahorseFormHost.loadRatioOf(120.0, 6), 1e-9)
    }

    @Test
    fun horseEquivalentPlain() {
        // 300 斤按百斤折一匹，当量 3 匹；常量口径见 spec()。
        assertEquals(3.0, TeahorseFormHost.equivalentOf(300.0), 1e-9)
    }

    @Test
    fun zeroHorseNoDivide() {
        // 驮马数为 0：总量仍可算，驮载比回 0，标推定态，禁止除零。
        val r = TeahorseFormHost.assess(FormInput(10.0, 10, 0))
        assertEquals(100.0, r.totalTea, 1e-9)
        assertEquals(0.0, r.loadPerHorse, 1e-9)
        assertEquals(FormMark.ASSUMED, r.mark)
        assertEquals(FormCode.ZERO_HORSE, r.code)
    }

    @Test
    fun emptyBrick() {
        // 空茶砖：单砖重 0，三项数值回 0，空态 EMPTY 而非非法。
        val r = TeahorseFormHost.assess(FormInput(0.0, 10, 3))
        assertEquals(0.0, r.totalTea, 1e-9)
        assertEquals(0.0, r.loadPerHorse, 1e-9)
        assertEquals(0.0, r.horseEquivalent, 1e-9)
        assertEquals(FormMark.EMPTY, r.mark)
        assertEquals(FormCode.EMPTY_BRICK, r.code)
    }

    @Test
    fun zeroCount() {
        // 零砖数：有砖重无砖块，总量为 0，与空砖分开留痕。
        val r = TeahorseFormHost.assess(FormInput(10.0, 0, 3))
        assertEquals(FormMark.EMPTY, r.mark)
        assertEquals(FormCode.ZERO_COUNT, r.code)
    }

    @Test
    fun negativeHorseInvalid() {
        // 负驮马无商贸意义，整批复核，数值回 0。
        val r = TeahorseFormHost.assess(FormInput(10.0, 10, -3))
        assertEquals(FormMark.INVALID, r.mark)
        assertEquals(FormCode.NEGATIVE_HORSE, r.code)
        assertEquals(0.0, r.totalTea, 1e-9)
    }

    @Test
    fun negativeWeightInvalid() {
        val r = TeahorseFormHost.assess(FormInput(-1.0, 10, 3))
        assertEquals(FormCode.NEGATIVE_BRICK, r.code)
    }

    @Test
    fun negativeCountInvalid() {
        val r = TeahorseFormHost.assess(FormInput(10.0, -2, 3))
        assertEquals(FormCode.NEGATIVE_COUNT, r.code)
    }

    @Test
    fun nanWeightNotFinite() {
        // NaN 参与乘除会污染链路，第一步收口为 NOT_FINITE，不抛异常。
        val r = TeahorseFormHost.assess(FormInput(Double.NaN, 10, 3))
        assertEquals(FormCode.NOT_FINITE, r.code)
        assertEquals(FormMark.INVALID, r.mark)
    }

    @Test
    fun infiniteWeightNotFinite() {
        // 无穷大同样属非有限值，按 NaN 同一路径收口。
        val r = TeahorseFormHost.assess(FormInput(Double.POSITIVE_INFINITY, 10, 3))
        assertEquals(FormCode.NOT_FINITE, r.code)
    }

    @Test
    fun overLimitInvalid() {
        // 单砖重超上限整批复核，不截断保留部分数值。
        val r = TeahorseFormHost.assess(FormInput(600.0, 10, 3))
        assertEquals(FormCode.OVER_LIMIT, r.code)
    }

    @Test
    fun assessIdempotent() {
        // 同序列输入两次核算结果逐字段一致，无隐藏随机或时钟依赖。
        val a = TeahorseFormHost.assess(FormInput(12.5, 8, 4))
        val b = TeahorseFormHost.assess(FormInput(12.5, 8, 4))
        assertEquals(a.totalTea, b.totalTea, 1e-9)
        assertEquals(a.loadPerHorse, b.loadPerHorse, 1e-9)
        assertEquals(a.horseEquivalent, b.horseEquivalent, 1e-9)
        assertEquals(a.mark, b.mark)
        assertEquals(a.code, b.code)
    }

    @Test
    fun bandBoundaryLowerAttribution() {
        // 比值恰为轻驮线 60：归平驮（低档上沿），临界批次不升入高档统计。
        assertEquals(LoadBand.BALANCED, TeahorseFormHost.loadBand(60.0))
        assertEquals(LoadBand.LIGHT, TeahorseFormHost.loadBand(59.9))
        assertEquals(LoadBand.HEAVY, TeahorseFormHost.loadBand(100.0))
        assertEquals(LoadBand.OVER, TeahorseFormHost.loadBand(150.0))
    }

    @Test
    fun statsSnapshotBuckets() {
        // 四条回执分入四个状态桶；档位分桶合计应等于轮次，供自洽校验。
        val rec = TeahorseFormStatsRecorder()
        rec.record(TeahorseFormHost.assess(FormInput(10.0, 20, 5)))
        rec.record(TeahorseFormHost.assess(FormInput(0.0, 10, 3)))
        rec.record(TeahorseFormHost.assess(FormInput(10.0, 10, 0)))
        rec.record(TeahorseFormHost.assess(FormInput(-1.0, 10, 3)))
        val s = rec.snapshot()
        assertEquals(4, s.rounds)
        assertEquals(1, s.plainCount)
        assertEquals(1, s.emptyCount)
        assertEquals(1, s.assumedCount)
        assertEquals(1, s.invalidCount)
        assertEquals(s.rounds, s.bandTotal())
    }

    @Test
    fun describeContainsFixedLabel() {
        // 描述串落固定中文标签，供注记对账；不含平台依赖格式器。
        val r = TeahorseFormHost.assess(FormInput(10.0, 20, 5))
        val text = TeahorseFormHost.describe(r)
        assertTrue(text.contains("茶量"))
        assertTrue(text.contains(TeahorseFormHost.bandLabel(r.band)))
    }

    @Test
    fun tallyAveragePerBrick() {
        // 200 茶 / 20 砖 = 块均 10 斤；空批次块均重回 0。
        val r = TeahorseFormHost.assess(FormInput(10.0, 20, 5))
        val tally = TeahorseFormHost.tally(r, 20)
        assertEquals(20, tally.brickCount)
        assertEquals(10.0, tally.averagePerBrick, 1e-9)
        assertEquals(0.0, TeahorseFormHost.averagePerBrick(100.0, 0), 1e-9)
    }

    @Test
    fun compareResultsDirection() {
        // 对比只看总茶量；相等记 TIED，不掺入驮载比口径。
        val left = TeahorseFormHost.assess(FormInput(10.0, 20, 5))
        val right = TeahorseFormHost.assess(FormInput(5.0, 20, 5))
        assertEquals(CompareDir.LEFT_HEAVIER, TeahorseFormHost.compareResults(left, right))
        val twin = TeahorseFormHost.assess(FormInput(10.0, 20, 5))
        assertEquals(CompareDir.TIED, TeahorseFormHost.compareResults(left, twin))
    }

    @Test
    fun wholeHorsesFloor() {
        // 整匹折马向下取整，零头不足一匹不高估成交。
        assertEquals(2L, TeahorseFormHost.wholeHorses(2.9))
        assertEquals(0L, TeahorseFormHost.wholeHorses(0.4))
    }

    @Test
    fun statsHeavyAndOverRounds() {
        // 超载批次单独入 over 桶；偏沉合计为重驮加超载。
        val rec = TeahorseFormStatsRecorder()
        rec.record(TeahorseFormHost.assess(FormInput(160.0, 1, 1)))
        rec.record(TeahorseFormHost.assess(FormInput(10.0, 20, 5)))
        val s = rec.snapshot()
        assertEquals(1, s.overRounds())
        assertEquals(1, s.heavyRounds())
        assertTrue(s.summarize().contains("轮次 2"))
    }

    // 手算：超幅判定 `w > MAX_BRICK_WEIGHT(500.0)`，等值不命中；500.0 合法落 PLAIN。
    @Test
    fun `单砖重恰为上限五百合法`() {
        val r = TeahorseFormHost.assess(FormInput(500.0, 10, 3))
        assertEquals(FormCode.OK, r.code)
        assertEquals(FormMark.PLAIN, r.mark)
    }

    // 手算：紧邻上限第一值 500.1 大于 500.0，归 OVER_LIMIT。
    @Test
    fun `紧邻上限五百点一超幅`() {
        val r = TeahorseFormHost.assess(FormInput(500.1, 10, 3))
        assertEquals(FormCode.OVER_LIMIT, r.code)
    }

    // 手算：档位线 100/150 归上一档下沿；99.9 小于 100 落平驮，149.9 小于 150 落重驮。
    @Test
    fun `档界紧邻下沿归属`() {
        assertEquals(LoadBand.BALANCED, TeahorseFormHost.loadBand(99.9))
        assertEquals(LoadBand.HEAVY, TeahorseFormHost.loadBand(149.9))
    }

    @Test
    fun specConstantsStable() {
        // 规格快照口径固定：百斤折马，上限数值与常量逐字一致。
        val spec = TeahorseFormHost.spec()
        assertEquals(100.0, spec.teaPerHorse, 1e-9)
        assertEquals(500.0, spec.maxBrickWeight, 1e-9)
        assertEquals(100_000, spec.maxBrickCount)
        assertEquals(100_000, spec.maxHorseCount)
    }
}
