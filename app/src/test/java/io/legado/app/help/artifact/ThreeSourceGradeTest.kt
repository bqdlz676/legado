package io.legado.app.help.artifact

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * KNOW-EXIST-01 三源打分收口单测：3 源 high / 2 源 medium / ≤1 源 low，空串落 low。
 */
class ThreeSourceGradeTest {

    @Test
    fun `三源一致为high两源为medium孤证为空为low`() {
        assertEquals("high", ThreeSourceGrade.grade("《诗经》；《毛诗疏》；《尔雅》"))
        assertEquals("medium", ThreeSourceGrade.grade("《史记》；《汉书》"))
        assertEquals("low", ThreeSourceGrade.grade("《庄子》"))
        assertEquals("low", ThreeSourceGrade.grade(""))
        assertEquals("low", ThreeSourceGrade.grade(null))
    }

    @Test
    fun `计源去空去重兼容中英文分隔符`() {
        assertEquals(3, ThreeSourceGrade.sourceCount("《诗经》; 《毛诗疏》；《尔雅》"))
        assertEquals(2, ThreeSourceGrade.sourceCount("《史记》；《史记》；《汉书》"))
        assertEquals(0, ThreeSourceGrade.sourceCount(" ； "))
    }

    @Test
    fun `low 不进默认命中 high medium 可进`() {
        assertFalse(ThreeSourceGrade.canDefault("《庄子》"))
        assertTrue(ThreeSourceGrade.canDefault("《史记》；《汉书》"))
        assertTrue(ThreeSourceGrade.canDefault("《诗经》；《毛诗疏》；《尔雅》"))
    }
}
