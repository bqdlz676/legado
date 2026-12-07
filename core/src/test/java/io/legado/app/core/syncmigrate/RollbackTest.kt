package io.legado.app.core.syncmigrate

import io.legado.app.core.syncmigrate.rollback.RollbackMachine
import io.legado.app.core.syncmigrate.rollback.RollbackOutcome
import io.legado.app.core.syncmigrate.rollback.RollbackStack
import io.legado.app.core.syncmigrate.rollback.RollbackStep
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

/**
 * rollback 单测（纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 * 覆盖：步骤构造校验、栈入栈出与栈顶、负时间戳拒绝、空栈失败、全量回退逆序留痕、
 * 失败步阻断停在最近一致点、不可逆步锁只读、前缀逆退清单、结论时间戳透传。
 */
class RollbackTest {

    private fun step(label: String, reversible: Boolean, atMs: Long = 10L) =
        RollbackStep(label = label, inverse = "undo-$label", reversible = reversible, appliedAtMs = atMs)

    // ---- 步骤构造 ----

    @Test
    fun `步骤空白标签构造拒绝`() {
        assertThrows(IllegalArgumentException::class.java) {
            RollbackStep(" ", "undo", true, 1L)
        }
    }

    @Test
    fun `步骤空白逆操作说明构造拒绝`() {
        assertThrows(IllegalArgumentException::class.java) {
            RollbackStep("s1", " ", true, 1L)
        }
    }

    @Test
    fun `步骤负时间戳构造拒绝`() {
        assertThrows(IllegalArgumentException::class.java) {
            step("s1", true, atMs = -1L)
        }
    }

    // ---- 栈 ----

    @Test
    fun `入栈出栈栈顶与计数一致`() {
        var stack = RollbackStack.Empty
        assertTrue(stack.isEmpty())
        assertNull(stack.top())
        stack = stack.push(step("s1", true))
        stack = stack.push(step("s2", true))
        assertEquals(2, stack.size())
        assertEquals("s2", stack.top()?.label)
        val popped = stack.pop()
        assertEquals(1, popped.size())
        assertEquals("s1", popped.top()?.label)
        assertFalse(stack.isEmpty())
    }

    @Test
    fun `空栈弹出仍为空栈不抛异常`() {
        val empty = RollbackStack.Empty.pop()
        assertTrue(empty.isEmpty())
        assertNull(empty.top())
    }

    // ---- 状态机 ----

    @Test
    fun `负决策时间戳拒绝`() {
        assertThrows(IllegalArgumentException::class.java) {
            RollbackMachine.rollback(RollbackStack.Empty, nowMs = -5L)
        }
    }

    @Test
    fun `空栈回退出失败结论`() {
        val outcome = RollbackMachine.rollback(RollbackStack.Empty, nowMs = 100L)
        assertTrue(outcome is RollbackOutcome.Failed)
        assertEquals(100L, outcome.atMs)
    }

    @Test
    fun `全部可逆全量回退逆序留痕`() {
        val stack = RollbackStack.Empty
            .push(step("s1", true, atMs = 10L))
            .push(step("s2", true, atMs = 20L))
            .push(step("s3", true, atMs = 30L))
        val outcome = RollbackMachine.rollback(stack, nowMs = 200L)
        assertTrue(outcome is RollbackOutcome.RolledBack)
        val rolled = outcome as RollbackOutcome.RolledBack
        assertEquals(3, rolled.undone.size)
        // 逆退先后：栈顶 s3 先逆，其次 s2，再 s1。
        assertEquals("s3", rolled.undone.first().label)
        assertEquals("s1", rolled.undone.last().label)
        assertEquals(200L, outcome.atMs)
    }

    @Test
    fun `失败步阻断停在最近一致点`() {
        val stack = RollbackStack.Empty
            .push(step("s1", true, atMs = 10L))
            .push(step("s2", true, atMs = 20L))
            .push(step("s3", true, atMs = 30L))
        val outcome = RollbackMachine.rollback(stack, failedLabel = "s2", nowMs = 300L)
        assertTrue(outcome is RollbackOutcome.PartialRollback)
        val partial = outcome as RollbackOutcome.PartialRollback
        assertEquals("s2", partial.blocked.label)
        assertEquals(1, partial.undone.size)
        assertEquals("s3", partial.undone.first().label)
        assertEquals(300L, outcome.atMs)
    }

    @Test
    fun `栈顶步失败时前缀逆退为空`() {
        val stack = RollbackStack.Empty.push(step("s1", true)).push(step("s2", true))
        val outcome = RollbackMachine.rollback(stack, failedLabel = "s2", nowMs = 40L)
        assertTrue(outcome is RollbackOutcome.PartialRollback)
        assertTrue((outcome as RollbackOutcome.PartialRollback).undone.isEmpty())
    }

    @Test
    fun `不可逆步锁只读前缀已逆退`() {
        val stack = RollbackStack.Empty
            .push(step("s1", reversible = false, atMs = 10L))
            .push(step("s2", true, atMs = 20L))
            .push(step("s3", true, atMs = 30L))
        val outcome = RollbackMachine.rollback(stack, nowMs = 400L)
        assertTrue(outcome is RollbackOutcome.ReadOnlyLocked)
        val locked = outcome as RollbackOutcome.ReadOnlyLocked
        assertEquals("s1", locked.lockedField)
        assertTrue(locked.reason.isNotBlank())
        assertEquals(2, locked.undone.size)
        assertEquals("s3", locked.undone.first().label)
        assertEquals(400L, outcome.atMs)
    }

    @Test
    fun `栈顶不可逆直接锁只读无前缀逆退`() {
        val stack = RollbackStack.Empty.push(step("s1", reversible = false))
        val outcome = RollbackMachine.rollback(stack, nowMs = 50L)
        assertTrue(outcome is RollbackOutcome.ReadOnlyLocked)
        val locked = outcome as RollbackOutcome.ReadOnlyLocked
        assertTrue(locked.undone.isEmpty())
        assertEquals("s1", locked.lockedField)
    }

    @Test
    fun `失败优先于不可逆判定`() {
        // s1 不可逆且被标失败：失败分支先命中，出部分回退而不是只读锁定。
        val stack = RollbackStack.Empty.push(step("s1", reversible = false))
        val outcome = RollbackMachine.rollback(stack, failedLabel = "s1", nowMs = 60L)
        assertTrue(outcome is RollbackOutcome.PartialRollback)
        assertEquals("s1", (outcome as RollbackOutcome.PartialRollback).blocked.label)
    }
}
