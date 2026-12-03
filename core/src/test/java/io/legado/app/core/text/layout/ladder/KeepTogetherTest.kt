package io.legado.app.core.text.layout.ladder

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 整块不可拆单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单⑨放不下整块挪页标 moved；⑩标题超整版心独占标 oversize。
 * 夹具行高 20px、最少连带正文 2 行、版心高 200px。
 */
class KeepTogetherTest {

    @Test
    fun `装饰加标题加最少正文放不下时整块挪页`() {
        // 改坏：余量不足仍判 kept，即红——页末孤悬标题。
        // 所需 = 装饰 10 + 标题 40 + 2 行正文 40 = 90；剩 3 行可用 60，不足。
        val moved = KeepTogether.keep(
            headingHeightPx = 40f,
            linesAvailable = 3,
            decorHeightPx = 10f,
            lineHeightPx = 20f,
            pageHeightPx = 200f,
        )
        assertTrue(moved.moved)
        assertFalse(moved.kept)
        assertFalse(moved.oversize)

        // 剩 5 行可用 100，够放 90，落本页。
        val kept = KeepTogether.keep(
            headingHeightPx = 40f,
            linesAvailable = 5,
            decorHeightPx = 10f,
            lineHeightPx = 20f,
            pageHeightPx = 200f,
        )
        assertTrue(kept.kept)
        assertFalse(kept.moved)
    }

    @Test
    fun `标题自身高过整版心独占一页标 oversize`() {
        // 改坏：超版心标题仍参与余量比较或判挪页，即红。
        val oversize = KeepTogether.keep(
            headingHeightPx = 220f,
            linesAvailable = 10,
            decorHeightPx = 10f,
            lineHeightPx = 20f,
            pageHeightPx = 200f,
        )
        assertTrue(oversize.oversize)
        assertTrue(oversize.kept)
        assertFalse(oversize.moved)
    }
}
