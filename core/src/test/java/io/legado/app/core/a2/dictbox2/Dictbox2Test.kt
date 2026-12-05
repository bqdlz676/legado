package io.legado.app.core.a2.dictbox2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * dictbox2 三件（DictBoxLookup2 装载查找 / BucketBuilder2 分桶排序 / Dictbox2Stats2 画像）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：首字分桶、桶内按键序排序、二分查找；缺桶 / 未命中兜底
 * ASSUMED，空白键 INVALID，重复键取后者与裁空白标 CLAMPED。固定下标由手工键序回算。
 */
class Dictbox2Test {

    // —— 正例 ——

    /** 正例：三个不同首字条目装入三个桶，全表条目数 3。 */
    @Test
    fun buildBucketsByFirstChar() {
        val entries = listOf(
            DictEntry2("书", "书籍"),
            DictEntry2("读", "阅读"),
            DictEntry2("籍", "籍贯"),
        )
        val build = DictBoxLookup2.build(entries)
        assertEquals(DictboxMark2.PLAIN, build.mark)
        assertEquals(3, build.box.size())
        assertEquals(3, build.box.bucketKeys().size)
    }

    /** 正例：同首字桶内按键升序，书写 先于 书香。 */
    @Test
    fun bucketInSortedOrder() {
        val entries = listOf(DictEntry2("书香", "香气"), DictEntry2("书写", "写字"))
        val build = DictBoxLookup2.build(entries)
        val bucket = build.box.buckets['书']!!
        assertEquals("书写", bucket[0].key)
        assertEquals("书香", bucket[1].key)
    }

    /** 正例：命中首字条目标记 PLAIN，落点下标 0，值落位。 */
    @Test
    fun lookupHitFound() {
        val entries = listOf(DictEntry2("书", "书籍"))
        val box = DictBoxLookup2.build(entries).box
        val hit = DictBoxLookup2.lookup(box, "书")
        assertTrue(hit.found)
        assertEquals("书籍", hit.entry?.value)
        assertEquals('书', hit.bucket)
        assertEquals(0, hit.probeIndex)
        assertEquals(DictboxMark2.PLAIN, hit.mark)
    }

    /** 正例：桶内第二条命中，二分落点下标 1。 */
    @Test
    fun lookupHitSecondEntry() {
        val entries = listOf(DictEntry2("书写", "写字"), DictEntry2("书香", "香气"))
        val box = DictBoxLookup2.build(entries).box
        val hit = DictBoxLookup2.lookup(box, "书香")
        assertTrue(hit.found)
        assertEquals(1, hit.probeIndex)
        assertEquals("香气", hit.entry?.value)
    }

    /** 正例：桶内未命中，落点为插入点 1，标 ASSUMED 兜底。 */
    @Test
    fun lookupMissingKeyInBucketAssumed() {
        val entries = listOf(DictEntry2("书写", "写字"), DictEntry2("书香", "香气"))
        val box = DictBoxLookup2.build(entries).box
        val miss = DictBoxLookup2.lookup(box, "书斋")
        assertFalse(miss.found)
        assertNull(miss.entry)
        assertEquals(1, miss.probeIndex)
        assertEquals(DictboxMark2.ASSUMED, miss.mark)
    }

    /** 正例：缺桶兜底 ASSUMED，桶首字留痕，落点 -1。 */
    @Test
    fun missingBucketAssumed() {
        val entries = listOf(DictEntry2("书", "书籍"))
        val box = DictBoxLookup2.build(entries).box
        val miss = DictBoxLookup2.lookup(box, "雨")
        assertFalse(miss.found)
        assertEquals('雨', miss.bucket)
        assertEquals(-1, miss.probeIndex)
        assertEquals(DictboxMark2.ASSUMED, miss.mark)
    }

    /** 正例：重复键后者覆盖前者，装载标 CLAMPED，重复计数 1。 */
    @Test
    fun duplicateKeyLastWins() {
        val entries = listOf(DictEntry2("书", "第一"), DictEntry2("书", "第二"))
        val build = DictBoxLookup2.build(entries)
        assertEquals(DictboxMark2.CLAMPED, build.mark)
        assertEquals(1, build.duplicateCount)
        val hit = DictBoxLookup2.lookup(build.box, "书")
        assertEquals("第二", hit.entry?.value)
    }

    /** 正例：三键桶内二分，中间键落点下标 1。 */
    @Test
    fun binarySearchOrder() {
        val entries = listOf(
            DictEntry2("书东", "东"),
            DictEntry2("书南", "南"),
            DictEntry2("书西", "西"),
        )
        val box = DictBoxLookup2.build(entries).box
        val hit = DictBoxLookup2.lookup(box, "书南")
        assertTrue(hit.found)
        assertEquals(1, hit.probeIndex)
    }

    // —— 边界 ——

    /** 边界：空表查找兜底 ASSUMED，桶首字 null。 */
    @Test
    fun emptyBoxAssumed() {
        val box = DictBoxLookup2.build(emptyList()).box
        val miss = DictBoxLookup2.lookup(box, "书")
        assertFalse(miss.found)
        assertNull(miss.bucket)
        assertEquals(-1, miss.probeIndex)
        assertEquals(DictboxMark2.ASSUMED, miss.mark)
        assertEquals(Dictbox2Stats2.Empty, Dictbox2Stats2Recorder().snapshot())
    }

    /** 边界：单条桶命中；同桶另一键未命中，插入点 1。 */
    @Test
    fun singleEntryBucket() {
        val entries = listOf(DictEntry2("书东", "东"))
        val box = DictBoxLookup2.build(entries).box
        assertTrue(DictBoxLookup2.lookup(box, "书东").found)
        val miss = DictBoxLookup2.lookup(box, "书西")
        assertFalse(miss.found)
        assertEquals(1, miss.probeIndex)
    }

    /** 边界：简繁不同字视为缺桶，精确匹配不串桶。 */
    @Test
    fun exactMatchCaseSensitive() {
        val entries = listOf(DictEntry2("书", "书籍"))
        val box = DictBoxLookup2.build(entries).box
        val miss = DictBoxLookup2.lookup(box, "書")
        assertFalse(miss.found)
        assertEquals('書', miss.bucket)
        assertEquals(DictboxMark2.ASSUMED, miss.mark)
    }

    /** 边界：键名首尾空白被裁后装载成功，标 CLAMPED；规整后可命中。 */
    @Test
    fun whitespaceNormalizedClamped() {
        val entries = listOf(DictEntry2(" 书 ", "a"))
        val build = DictBoxLookup2.build(entries)
        assertEquals(DictboxMark2.CLAMPED, build.mark)
        val hit = DictBoxLookup2.lookup(build.box, "书")
        assertTrue(hit.found)
        assertEquals("a", hit.entry?.value)
    }

    // —— 非法 ——

    /** 非法：空白键条目剔除，计非法 1，装载标 INVALID，桶内无条目。 */
    @Test
    fun blankEntrySkipped() {
        val entries = listOf(DictEntry2("", "x"))
        val build = DictBoxLookup2.build(entries)
        assertEquals(DictboxMark2.INVALID, build.mark)
        assertEquals(1, build.invalidCount)
        assertEquals(0, build.box.size())
    }

    /** 非法：查找空白键标 INVALID，不入桶查找。 */
    @Test
    fun blankLookupInvalid() {
        val entries = listOf(DictEntry2("书", "书籍"))
        val box = DictBoxLookup2.build(entries).box
        val miss = DictBoxLookup2.lookup(box, "   ")
        assertEquals(DictboxMark2.INVALID, miss.mark)
        assertFalse(miss.found)
        assertNull(miss.bucket)
    }

    /** 非法 / 对账：记录器三态分桶与命中 / 未命中计数对账。 */
    @Test
    fun recorderBuckets() {
        val recorder = Dictbox2Stats2Recorder()
        recorder.recordBuild(DictboxMark2.CLAMPED, 2)
        recorder.recordLookup(DictboxMark2.PLAIN, hit = true)
        recorder.recordLookup(DictboxMark2.ASSUMED, hit = false)
        recorder.recordBuild(DictboxMark2.INVALID, 0)
        val snap = recorder.snapshot()
        assertEquals(3, snap.rounds)
        assertEquals(2, snap.buildOps)
        assertEquals(1, snap.lookupOps)
        assertEquals(2, snap.bucketCount)
        assertEquals(1, snap.hitCount)
        assertEquals(1, snap.missCount)
        assertEquals(1, snap.clampedCount)
        assertEquals(1, snap.assumedCount)
        assertEquals(1, snap.invalidCount)
    }
}
