package io.legado.app.core.a2.selmatch2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * selmatch2 三件（SelMatch2 / SelSpec2 / SelMatchStats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：标签 / 类 / ID 复合段命中；后代组合沿父链回溯；
 * 特异性三元组字典序比较；不匹配原因逐类标注；空选择器与残缺复合段判非法。
 */
class SelMatch2Test {

    /** 测试树：div#root.a → span#main.b.c → em。 */
    private fun tree(): Triple<SelNode2, SelNode2, SelNode2> {
        val root = SelNode2("div", "root", listOf("a"), null)
        val child = SelNode2("span", "main", listOf("b", "c"), root)
        val grand = SelNode2("em", null, emptyList(), child)
        return Triple(root, child, grand)
    }

    /** 正常：标签选择器命中根节点，特异性 (0,0,1)。 */
    @Test
    fun plainTagMatch() {
        val (root, _, _) = tree()
        val result = SelMatch2.match("div", root)
        assertTrue(result.matched)
        assertEquals(SelReason2.NONE, result.reason)
        assertEquals(SelSpecTriple2(0, 0, 1), result.specificity)
    }

    /** 正常：标签名大小写不敏感。 */
    @Test
    fun plainTagCaseInsensitive() {
        val (root, _, _) = tree()
        assertTrue(SelMatch2.match("DIV", root).matched)
    }

    /** 正常：ID 选择器命中子节点。 */
    @Test
    fun plainIdMatch() {
        val (_, child, _) = tree()
        val result = SelMatch2.match("#main", child)
        assertTrue(result.matched)
        assertEquals(SelSpecTriple2(1, 0, 0), result.specificity)
    }

    /** 正常：类选择器命中带子类的节点。 */
    @Test
    fun plainClassMatch() {
        val (_, child, _) = tree()
        val result = SelMatch2.match(".b", child)
        assertTrue(result.matched)
        assertEquals(SelSpecTriple2(0, 1, 0), result.specificity)
    }

    /** 正常：标签 + 类 + ID 复合段同时满足，特异性 (1,1,1)。 */
    @Test
    fun plainCompoundMatch() {
        val (_, child, _) = tree()
        val result = SelMatch2.match("span.c#main", child)
        assertTrue(result.matched)
        assertEquals(SelSpecTriple2(1, 1, 1), result.specificity)
    }

    /** 正常：后代组合 `div span` 命中子节点，特异性 (0,0,2)。 */
    @Test
    fun descendantCombinatorMatch() {
        val (_, child, _) = tree()
        val result = SelMatch2.match("div span", child)
        assertTrue(result.matched)
        assertEquals(SelSpecTriple2(0, 0, 2), result.specificity)
    }

    /** 正常：两级后代链 `div span em` 命中孙节点。 */
    @Test
    fun descendantChainTwoLevels() {
        val (_, _, grand) = tree()
        assertTrue(SelMatch2.match("div span em", grand).matched)
    }

    /** 边界：特异性 ID 压过双类：(1,0,0) > (0,2,0)。 */
    @Test
    fun specificityIdBeatsClass() {
        val idSpec = SelSpecTriple2(1, 0, 0)
        val clsSpec = SelSpecTriple2(0, 2, 0)
        assertEquals(1, SelSpecTriple2.compare(idSpec, clsSpec))
        assertTrue(idSpec > clsSpec)
    }

    /** 边界：特异性类压过标签：(0,1,0) > (0,0,1)。 */
    @Test
    fun specificityClassBeatsTag() {
        val clsSpec = SelSpecTriple2(0, 1, 0)
        val tagSpec = SelSpecTriple2(0, 0, 1)
        assertEquals(1, SelSpecTriple2.compare(clsSpec, tagSpec))
        assertTrue(clsSpec > tagSpec)
    }

    /** 非法：标签不匹配，原因 NO_TAG_MATCH。 */
    @Test
    fun noTagMatchReason() {
        val (root, _, _) = tree()
        val result = SelMatch2.match("p", root)
        assertFalse(result.matched)
        assertEquals(SelReason2.NO_TAG_MATCH, result.reason)
        assertEquals(SelMark2.INVALID, result.mark)
    }

    /** 非法：ID 不匹配，原因 NO_ID_MATCH。 */
    @Test
    fun noIdMatchReason() {
        val (_, child, _) = tree()
        val result = SelMatch2.match("#nope", child)
        assertFalse(result.matched)
        assertEquals(SelReason2.NO_ID_MATCH, result.reason)
    }

    /** 非法：类缺失，原因 NO_CLASS_MATCH。 */
    @Test
    fun noClassMatchReason() {
        val (_, child, _) = tree()
        val result = SelMatch2.match(".nope", child)
        assertFalse(result.matched)
        assertEquals(SelReason2.NO_CLASS_MATCH, result.reason)
    }

    /** 非法：祖先链上找不到匹配段，原因 NO_ANCESTOR_MATCH。 */
    @Test
    fun noAncestorMatchReason() {
        val (_, child, _) = tree()
        val result = SelMatch2.match("section span", child)
        assertFalse(result.matched)
        assertEquals(SelReason2.NO_ANCESTOR_MATCH, result.reason)
    }

    /** 非法：空选择器记 SELECTOR_EMPTY；残缺点号复合段记 COMPOUND_INVALID。 */
    @Test
    fun invalidSelectorBlankAndMalformed() {
        val (root, _, _) = tree()
        val blank = SelMatch2.match("   ", root)
        assertFalse(blank.matched)
        assertEquals(SelReason2.SELECTOR_EMPTY, blank.reason)
        assertEquals(SelMark2.INVALID, blank.mark)

        val malformed = SelMatch2.match(".", root)
        assertFalse(malformed.matched)
        assertEquals(SelReason2.COMPOUND_INVALID, malformed.reason)
    }

    /** 正常：累加器对账命中 / 未命中 / 复合段数与三态分桶；Empty 全零。 */
    @Test
    fun statsRecorderSnapshotAndEmptyBaseline() {
        val (root, child, grand) = tree()
        val recorder = SelMatchStats2Recorder()
        recorder.recordResult(SelMatch2.match("div", root))
        recorder.recordResult(SelMatch2.match("div span", child))
        recorder.recordResult(SelMatch2.match("div span em", grand))
        recorder.recordResult(SelMatch2.match("p", root))
        val stats = recorder.snapshot()
        assertEquals(4, stats.rounds)
        assertEquals(3, stats.matchCount)
        assertEquals(1, stats.unmatchedCount)
        assertEquals(1 + 2 + 3 + 1, stats.compoundCount)
        assertEquals(1, stats.invalidCount)
        assertEquals(0, stats.assumedCount)
        assertEquals(0, stats.clampedCount)
        assertEquals(SelMatchStats2.Empty, SelMatchStats2.snapshot(0, 0, 0, 0, 0, 0, 0))
    }
}
