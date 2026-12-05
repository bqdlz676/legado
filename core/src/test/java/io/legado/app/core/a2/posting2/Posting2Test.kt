package io.legado.app.core.a2.posting2

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * posting2 三件（PostingKernel2 集合运算 / DeltaCodec2 编解码 / Posting2Stats2 画像）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：差分存相邻间隔；求交双指针、求并归并去重；空表 ASSUMED，
 * 未排序 / 重复归一标 CLAMPED，负 id / 负差分标 INVALID。固定期望值由手工差分回算。
 */
class Posting2Test {

    // —— 正例 ——

    /** 正例：[10,12,15,20] 编码首元素 10，差分 [2,3,5]，PLAIN。 */
    @Test
    fun encodeKnownDeltas() {
        val code = DeltaCodec2.encode(listOf(10, 12, 15, 20))
        assertEquals(10, code.first)
        assertArrayEquals(intArrayOf(2, 3, 5), code.deltas)
        assertEquals(PostingMark2.PLAIN, code.mark)
    }

    /** 正例：编码 → 解码回环，还原递增表与原表一致。 */
    @Test
    fun decodeRoundtrip() {
        val original = listOf(10, 12, 15, 20)
        val code = DeltaCodec2.encode(original)
        val back = DeltaCodec2.decode(code.first, code.deltas)
        assertEquals(PostingMark2.PLAIN, back.mark)
        assertEquals(original, back.ids)
    }

    /** 正例：首元素 4、差分 [3,1] 还原为 [4,7,8]。 */
    @Test
    fun decodeKnownValues() {
        val back = DeltaCodec2.decode(4, intArrayOf(3, 1))
        assertEquals(listOf(4, 7, 8), back.ids)
    }

    /** 正例：求交 [1,3,5,7] 与 [3,5,9] 得 [3,5]；记录器分桶对账。 */
    @Test
    fun intersectCommon() {
        val recorder = Posting2Stats2Recorder()
        val r = PostingKernel2.intersect(listOf(1, 3, 5, 7), listOf(3, 5, 9))
        recorder.recordIntersect(r.mark)
        assertEquals(listOf(3, 5), r.ids)
        assertEquals(false, r.empty)
        assertEquals(PostingMark2.PLAIN, r.mark)
        val snap = recorder.snapshot()
        assertEquals(1, snap.intersectOps)
        assertEquals(0, snap.clampedCount)
    }

    /** 正例：求并 [1,3] 与 [3,5] 归并去重为 [1,3,5]。 */
    @Test
    fun unionMerged() {
        val r = PostingKernel2.union(listOf(1, 3), listOf(3, 5))
        assertEquals(listOf(1, 3, 5), r.ids)
        assertEquals(PostingMark2.PLAIN, r.mark)
    }

    /** 正例：归一化 [5,1,3,1] 排序去重为 [1,3,5]，次序被规整标 CLAMPED。 */
    @Test
    fun normalizeSortedDistinct() {
        val r = PostingKernel2.normalize(listOf(5, 1, 3, 1))
        assertEquals(listOf(1, 3, 5), r.ids)
        assertEquals(PostingMark2.CLAMPED, r.mark)
    }

    /** 正例：压缩率手工回算 4/4=1.0；原始计数非牢记 0.0。 */
    @Test
    fun compressionRatioKnown() {
        assertEquals(1.0, PostingKernel2.compressionRatio(4, 4), 1e-9)
        assertEquals(0.0, PostingKernel2.compressionRatio(0, 4), 1e-9)
        assertEquals(0.5, PostingKernel2.compressionRatio(8, 4), 1e-9)
    }

    /** 正例：单元素表编码首元素即该值、差分空；解码还原单元素。 */
    @Test
    fun singleElementRoundtrip() {
        val code = DeltaCodec2.encode(listOf(42))
        assertEquals(42, code.first)
        assertArrayEquals(IntArray(0), code.deltas)
        val back = DeltaCodec2.decode(code.first, code.deltas)
        assertEquals(listOf(42), back.ids)
    }

    // —— 边界 ——

    /** 边界：空表编码 / 空差分解码标 ASSUMED，快照为 Empty 基线。 */
    @Test
    fun emptyListAssumed() {
        val code = DeltaCodec2.encode(emptyList())
        assertEquals(PostingMark2.ASSUMED, code.mark)
        assertArrayEquals(IntArray(0), code.deltas)
        val back = DeltaCodec2.decode(0, IntArray(0))
        assertEquals(PostingMark2.ASSUMED, back.mark)
        assertTrue(back.ids.isEmpty())
        assertEquals(Posting2Stats2.Empty, Posting2Stats2Recorder().snapshot())
    }

    /** 边界：重复 id 归一去重为单元素，标 CLAMPED。 */
    @Test
    fun duplicatesClamped() {
        val r = PostingKernel2.normalize(listOf(2, 2, 2))
        assertEquals(listOf(2), r.ids)
        assertEquals(PostingMark2.CLAMPED, r.mark)
    }

    /** 边界：乱序表归一为升序，标 CLAMPED。 */
    @Test
    fun unsortedClamped() {
        val r = PostingKernel2.normalize(listOf(7, 3))
        assertEquals(listOf(3, 7), r.ids)
        assertEquals(PostingMark2.CLAMPED, r.mark)
    }

    /** 边界：求交时任一表为空，结果空集标 ASSUMED。 */
    @Test
    fun intersectEmptyOther() {
        val r = PostingKernel2.intersect(listOf(1, 2), emptyList())
        assertTrue(r.empty)
        assertEquals(PostingMark2.ASSUMED, r.mark)
    }

    /** 边界：求并两表皆空，结果空集标 ASSUMED。 */
    @Test
    fun unionAllEmptyAssumed() {
        val r = PostingKernel2.union(emptyList(), emptyList())
        assertTrue(r.empty)
        assertEquals(PostingMark2.ASSUMED, r.mark)
    }

    // —— 非法 ——

    /** 非法：负 id 归一 / 求交均标 INVALID，结果不入集。 */
    @Test
    fun negativeIdInvalid() {
        val norm = PostingKernel2.normalize(listOf(-1, 2))
        assertEquals(PostingMark2.INVALID, norm.mark)
        assertTrue(norm.ids.isEmpty())
        val inter = PostingKernel2.intersect(listOf(-1, 2), listOf(2))
        assertEquals(PostingMark2.INVALID, inter.mark)
    }

    /** 非法：负差分不可还原，解码标 INVALID。 */
    @Test
    fun negativeGapInvalid() {
        val back = DeltaCodec2.decode(1, intArrayOf(-2))
        assertEquals(PostingMark2.INVALID, back.mark)
        assertTrue(back.ids.isEmpty())
        val orphan = DeltaCodec2.decode(7, IntArray(0))
        assertEquals(PostingMark2.INVALID, orphan.mark)
    }
}
