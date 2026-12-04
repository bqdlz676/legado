package io.legado.app.core.text.layout.ladder

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 标题档位解析单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单①depth 越界钳制标 clamped；②未知档位回落 SECTION 标 invalid。
 */
class HeadingLevelTest {

    @Test
    fun `depth 越界钳到 1 到 4 并标 clamped`() {
        // 改坏：零 / 负值漏钳，或钳了不标 clamped，即红。
        val low = HeadingLevel.depthOf(0)
        assertEquals(HeadingLevel.VOLUME, low.level)
        assertTrue(low.clamped)
        assertFalse(low.invalid)

        val high = HeadingLevel.depthOf(9)
        assertEquals(HeadingLevel.SECTION, high.level)
        assertTrue(high.clamped)

        val ok = HeadingLevel.depthOf(3)
        assertEquals(HeadingLevel.CHAPTER, ok.level)
        assertFalse(ok.clamped)
    }

    @Test
    fun `未知档位回落 SECTION 并标 invalid`() {
        // 改坏：未知名漏回落，或回落不标 invalid，即红。
        val unknown = HeadingLevel.decode("preface")
        assertEquals(HeadingLevel.SECTION, unknown.level)
        assertTrue(unknown.invalid)

        val blank = HeadingLevel.decode("")
        assertEquals(HeadingLevel.SECTION, blank.level)
        assertTrue(blank.invalid)

        val named = HeadingLevel.decode("volume")
        assertEquals(HeadingLevel.VOLUME, named.level)
        assertFalse(named.invalid)

        val numeric = HeadingLevel.decode("4")
        assertEquals(HeadingLevel.SECTION, numeric.level)
        assertFalse(numeric.invalid)
    }
}
