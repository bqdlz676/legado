package io.legado.app.core.text.layout.thinout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 要素抽稀内核单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件口径：priority 越界钳制并留痕；坐标非有限判 invalid 丢弃；格网几何非法
 * 退化为单桶不丢全部；空输入标 empty；越网格钳边不丢弃；同桶重要度高者分数更高；
 * minKeep 必保留；cap 小于核心总数时抬升；间距过近合并只留高分者并记录被并 id；
 * 同输入两次结果逐项一致；统计与输入对账。每条用例标注「改坏哪条生产规则会让它红」。
 * 本文件不改动生产件，不跑编译、不接渲染层。
 */
class ThinoutKernelTest {

    private fun feature(
        id: String,
        priority: Double,
        x: Double,
        y: Double,
        minKeep: Boolean = false,
    ): Feature = Feature.create(id, priority, x, y, minKeep)

    @Test
    fun `priority 越界钳制并标 clamped`() {
        // 红点：越界 priority 未钳到边界，或钳了却不留痕 clamped，本用例红。
        val high = feature("h", 1.4, 10.0, 10.0)
        assertEquals(1.0, high.priority, 1e-9)
        assertTrue(high.clamped)

        val low = feature("l", -0.3, 10.0, 10.0)
        assertEquals(0.0, low.priority, 1e-9)
        assertTrue(low.clamped)

        val normal = feature("n", 0.5, 10.0, 10.0)
        assertEquals(0.5, normal.priority, 1e-9)
        assertTrue(!normal.clamped)
    }

    @Test
    fun `坐标非有限判 invalid 并被丢弃`() {
        // 红点：NaN / ∞ 坐标进了桶或进了输出，本用例红。
        val badX = feature("bad-x", 0.8, Double.NaN, 10.0)
        val badY = feature("bad-y", 0.8, 10.0, Double.NEGATIVE_INFINITY)
        assertTrue(badX.invalid)
        assertTrue(badY.invalid)

        val good = feature("good", 0.8, 10.0, 10.0)
        val buckets = Bucket.bucket(listOf(badX, badY, good), 64.0, 1080.0, 1920.0)
        assertEquals(1, buckets.cells.flatMap { it.features }.size)

        val result = Select.select(listOf(badX, badY, good), 10, 0.0)
        assertEquals(1, result.kept.size)
        assertEquals("good", result.kept.first().feature.id)
    }

    @Test
    fun `格网几何非法退化为单桶且不丢全部`() {
        // 红点：cellPx ≤0 或 gridW / gridH ≤0 时要素被清空，本用例红。
        val items = listOf(feature("a", 0.7, 10.0, 10.0), feature("b", 0.6, 20.0, 20.0))

        val byCell = Bucket.bucket(items, 0.0, 1080.0, 1920.0)
        assertTrue(byCell.invalid)
        assertEquals(1, byCell.cells.size)
        assertEquals(2, byCell.cells.first().features.size)

        val byWidth = Bucket.bucket(items, 64.0, 0.0, 1920.0)
        assertTrue(byWidth.invalid)
        assertEquals(2, byWidth.cells.first().features.size)

        val byHeight = Bucket.bucket(items, 64.0, 1080.0, -1.0)
        assertTrue(byHeight.invalid)
        assertEquals(2, byHeight.cells.first().features.size)
    }

    @Test
    fun `空输入标 empty`() {
        // 红点：空输入未标 empty，或分桶结果里冒出空桶，本用例红。
        val buckets = Bucket.bucket(emptyList(), 64.0, 1080.0, 1920.0)
        assertTrue(buckets.empty)
        assertTrue(buckets.cells.isEmpty())

        val result = Select.select(emptyList(), 10, 0.0)
        assertTrue(result.kept.isEmpty())
    }

    @Test
    fun `越网格坐标钳到边缘桶且不丢弃`() {
        // 红点：x / y 越界要素被丢出分桶，或钳边未计 outOfGrid，本用例红。
        val inside = feature("in", 0.7, 10.0, 10.0)
        val beyondX = feature("out-x", 0.6, 200.0, 10.0)
        val beyondY = feature("out-y", 0.5, 10.0, 200.0)
        val buckets = Bucket.bucket(listOf(inside, beyondX, beyondY), 50.0, 100.0, 100.0)

        assertEquals(3, buckets.cells.flatMap { it.features }.size)
        assertEquals(2, buckets.outOfGridCount)
        val lastCol = buckets.cells.first { it.col == 1 }
        assertTrue(lastCol.features.any { it.id == "out-x" })
        val lastRow = buckets.cells.first { it.row == 1 }
        assertTrue(lastRow.features.any { it.id == "out-y" })
    }

    @Test
    fun `同桶内重要度高者分数更高`() {
        // 红点：同桶分数不随重要度单调（高重要度分数 ≤ 低重要度），本用例红。
        val high = feature("high", 0.9, 10.0, 10.0)
        val low = feature("low", 0.2, 11.0, 11.0)
        val bucket = BucketCell(col = 0, row = 0, features = listOf(high, low))

        val highScore = Score.score(high, bucket)
        val lowScore = Score.score(low, bucket)
        assertTrue(highScore > lowScore)
        // 反向比较一致：两组输入比较结果不得互相矛盾。
        assertTrue(lowScore < highScore)

        val emptyBucket = BucketCell(0, 0, emptyList())
        assertEquals(0.0, Score.score(high, emptyBucket), 1e-9)
    }

    @Test
    fun `minKeep 要素必被保留并标 keptMin`() {
        // 红点：容量吃紧时核心城邑被分数补足位挤掉，本用例红。
        val core = feature("core", 0.1, 10.0, 10.0, minKeep = true)
        val rich = feature("rich", 0.9, 30.0, 30.0)
        val second = feature("second", 0.8, 40.0, 40.0)
        val result = Select.select(listOf(core, rich, second), cap = 1, spacingPx = 0.0)

        assertEquals(1, result.kept.size)
        val kept = result.kept.first()
        assertEquals("core", kept.feature.id)
        assertEquals(KeepTag.KEPT_MIN, kept.tag)
    }

    @Test
    fun `cap 小于核心总数时抬升并标 capRaised`() {
        // 红点：核心要素数超过 cap 时被丢，或抬升未留痕 capRaised，本用例红。
        val cores = listOf(
            feature("c1", 0.3, 10.0, 10.0, minKeep = true),
            feature("c2", 0.3, 20.0, 20.0, minKeep = true),
            feature("c3", 0.3, 30.0, 30.0, minKeep = true),
        )
        val result = Select.select(cores, cap = 1, spacingPx = 0.0)

        assertTrue(result.capRaised)
        assertEquals(3, result.kept.size)
        assertEquals(3, result.keptMinCount)
        assertTrue(result.kept.all { it.tag == KeepTag.KEPT_MIN })
    }

    @Test
    fun `间距过近合并只留高分者并记录被合并 id`() {
        // 红点：近距两点互相保留重复压点；或低分者反留、高分者被并；被并 id 未记入保留者，本用例红。
        val winner = feature("winner", 0.9, 10.0, 10.0)
        val loser = feature("loser", 0.2, 11.0, 10.0)
        val far = feature("far", 0.5, 300.0, 300.0)
        val result = Select.select(listOf(winner, loser, far), cap = 10, spacingPx = 5.0)

        assertEquals(2, result.kept.size)
        val keptWinner = result.kept.first { it.feature.id == "winner" }
        assertEquals(listOf("loser"), keptWinner.mergedIds)
        assertEquals(1, result.mergedCount)
        assertEquals(1, result.mergedGroupCount)
        assertTrue(result.kept.none { it.feature.id == "loser" })

        assertEquals(1, result.merged.size)
        val absorbed = result.merged.first()
        assertEquals("loser", absorbed.feature.id)
        assertEquals(KeepTag.MERGED, absorbed.tag)
        assertEquals("winner", absorbed.mergedInto)
    }

    @Test
    fun `同输入两次调用结果逐项相同`() {
        // 红点：排序兜底不确定，两次调用顺序 / 标记 / 合并清单逐项漂移，本用例红。
        val items = listOf(
            feature("a", 0.6, 10.0, 10.0),
            feature("b", 0.9, 12.0, 10.0),
            feature("c", 0.4, 200.0, 200.0, minKeep = true),
            feature("d", 0.7, 300.0, 300.0),
        )
        val first = Select.select(items, cap = 3, spacingPx = 5.0)
        val second = Select.select(items, cap = 3, spacingPx = 5.0)

        assertEquals(first.kept.size, second.kept.size)
        for (pair in first.kept.zip(second.kept)) {
            assertEquals(pair.first.feature.id, pair.second.feature.id)
            assertEquals(pair.first.score, pair.second.score, 1e-9)
            assertEquals(pair.first.tag, pair.second.tag)
            assertEquals(pair.first.mergedIds, pair.second.mergedIds)
        }
        assertEquals(first.merged.size, second.merged.size)
        for (pair in first.merged.zip(second.merged)) {
            assertEquals(pair.first.feature.id, pair.second.feature.id)
            assertEquals(pair.first.tag, pair.second.tag)
            assertEquals(pair.first.mergedInto, pair.second.mergedInto)
        }
    }

    @Test
    fun `统计快照与输入逐项对账`() {
        // 红点：统计计数与分桶 / 抽稀结果对不上（输入、非法、钳制、核心、被并、最大桶、间距），本用例红。
        val items = listOf(
            feature("core-1", 0.3, 10.0, 10.0, minKeep = true),
            feature("core-2", 1.5, 20.0, 20.0, minKeep = true),
            feature("rich", 0.9, 30.0, 30.0),
            feature("poor", 0.2, 31.0, 30.0),
            feature("broken", 0.8, Double.NaN, 40.0),
        )
        val buckets = Bucket.bucket(items, 64.0, 1080.0, 1920.0)
        val result = Select.select(items, cap = 10, spacingPx = 5.0, buckets = buckets)

        val stats = ThinStats()
        stats.recordInput(items)
        stats.recordBuckets(buckets)
        stats.recordSelect(result)
        val snapshot = stats.snapshot()

        assertEquals(5, snapshot.inputCount)
        assertEquals(1, snapshot.invalidCount)
        assertEquals(1, snapshot.clampedCount)
        assertEquals(result.kept.size, snapshot.outputCount)
        assertEquals(result.keptMinCount, snapshot.keptMinCount)
        assertEquals(result.filledCount, snapshot.filledCount)
        assertEquals(result.mergedCount, snapshot.absorbedCount)
        assertEquals(result.mergedGroupCount, snapshot.mergedGroupCount)
        assertEquals(buckets.outOfGridCount, snapshot.outOfGridCount)
        assertEquals(buckets.cells.maxOf { it.features.size }, snapshot.maxBucketSize)
        assertTrue(snapshot.avgSpacing >= 0.0)
    }
}
