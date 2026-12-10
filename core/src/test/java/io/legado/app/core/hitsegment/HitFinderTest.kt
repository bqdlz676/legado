// 查找/合并/去重验收：仅用 JUnit Test 与 Assert，覆盖规格列出的全部边界分支
package io.legado.app.core.hitsegment

import io.legado.app.core.hitsegment.find.HitDedupe
import io.legado.app.core.hitsegment.find.HitFinder
import io.legado.app.core.hitsegment.find.HitMerger
import io.legado.app.core.hitsegment.find.HitRange
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HitFinderTest {

    @Test fun `大小写不敏感命中`() {
        val r = HitFinder.findAll("AbC abc", "abc", 0)
        assertEquals(2, r.size)
        // 依原文下标：AbC 占 0..2，空格在 3，第二处 abc 起点 4。
        assertEquals(4, r[1].start)
    }

    @Test fun `非重叠匹配`() {
        // "aaa" 中找 "aa"：非重叠只命中 0..2，不再从偏移 1 叠出第二次
        val r = HitFinder.findAll("aaa", "aa", 0)
        assertEquals(1, r.size)
        assertEquals(0, r[0].start)
        assertEquals(2, r[0].end)
    }

    @Test fun `结果按 start 升序`() {
        val r = HitFinder.findAll("x ab y ab", "ab", 0)
        assertTrue(r[0].start < r[1].start)
        assertEquals(2, r.size)
    }

    @Test fun `空 needle 返回空`() {
        assertTrue(HitFinder.findAll("abc", "", 0).isEmpty())
    }

    @Test fun `limit 0 不限数量`() {
        val r = HitFinder.findAll("ab ab ab", "ab", 0)
        assertEquals(3, r.size)
    }

    @Test fun `limit 正数截断`() {
        val r = HitFinder.findAll("ab ab ab", "ab", 2)
        assertEquals(2, r.size)
    }

    @Test fun `无命中返回空`() {
        assertTrue(HitFinder.findAll("hello", "z", 0).isEmpty())
    }

    @Test fun `needle 长于文本返回空`() {
        assertTrue(HitFinder.findAll("ab", "abc", 0).isEmpty())
    }

    @Test fun `合并间隙内相邻段合并`() {
        val src = listOf(HitRange(0, 2), HitRange(3, 5))
        val m = HitMerger.merge(src, 1)
        assertEquals(1, m.size)
        assertEquals(0, m[0].start)
        assertEquals(5, m[0].end)
    }

    @Test fun `间隙超阈值不合并`() {
        val src = listOf(HitRange(0, 2), HitRange(5, 7))
        assertEquals(2, HitMerger.merge(src, 1).size)
    }

    @Test fun `负 gap 归零只合并相邻`() {
        val src = listOf(HitRange(0, 2), HitRange(3, 4))
        val m = HitMerger.merge(src, -5)
        assertEquals(2, m.size)
    }

    @Test fun `重复区间去重保留首个`() {
        val src = listOf(HitRange(0, 2), HitRange(0, 2), HitRange(3, 5))
        val u = HitDedupe.unique(src)
        assertEquals(2, u.size)
        assertEquals(0, u[0].start)
        assertEquals(3, u[1].start)
    }
}
