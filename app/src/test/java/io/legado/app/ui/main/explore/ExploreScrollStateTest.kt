package io.legado.app.ui.main.explore

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 发现列表滚动锚点单测（纯 JVM）：新开行保留点击行置顶、已展开行复用原偏移、
 * 换行走新锚点。
 */
class ExploreScrollStateTest {
    @Test fun openingKeepsTheClickedRowTop() {
        assertEquals((12 to 240) to 240, exploreScrollState(null, 12, 240))
    }

    @Test fun loadedExpansionReusesTheOriginalOffset() {
        assertEquals(null to 240, exploreScrollState(12 to 240, 12, 0))
    }

    @Test fun aDifferentRowStartsASeparateAnchor() {
        assertEquals((18 to 96) to 96, exploreScrollState(12 to 240, 18, 96))
    }
}
