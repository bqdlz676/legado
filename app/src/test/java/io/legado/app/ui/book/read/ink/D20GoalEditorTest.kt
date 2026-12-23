package io.legado.app.ui.book.read.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 阅读目标草稿校验纯逻辑单测（交付 6）。
 */
class D20GoalEditorTest {

    @Test
    fun `合法数字目标原样采用`() {
        val goals = GoalDraft("30", "3").validate()
        assertEquals(30, goals?.dailyMinutes)
        assertEquals(3, goals?.weeklyDays)
    }

    @Test
    fun `非数字与负数非法返回空`() {
        assertNull(GoalDraft("abc", "3").validate())
        assertNull(GoalDraft("", "3").validate())
        assertNull(GoalDraft("-5", "3").validate())
        assertNull(GoalDraft("30", "x").validate())
    }

    @Test
    fun `每周天数负数同样记非法返回空`() {
        assertNull(GoalDraft("30", "-3").validate())
    }

    @Test
    fun `越界目标夹到上限`() {
        val goals = GoalDraft("9999", "12").validate()
        assertEquals(24 * 60, goals?.dailyMinutes)
        assertEquals(7, goals?.weeklyDays)
    }

    @Test
    fun `零目标表示未设置进度不除零`() {
        val goals = GoalDraft("0", "0").validate()
        assertEquals(0, goals?.dailyMinutes)
        assertEquals(0, goals?.weeklyDays)
        assertEquals(false, goals?.dailySet)
        assertEquals(false, goals?.weeklySet)
    }
}
