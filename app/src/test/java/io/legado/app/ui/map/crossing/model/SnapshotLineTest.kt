package io.legado.app.ui.map.crossing.model

import io.legado.app.ui.map.crossing.model.BattleStatus
import io.legado.app.ui.map.crossing.model.TurnSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 快照链单测：锁定只读 List 口径（顺序 / 下标 / 末份 / 迭代）与不可变性——
 * 追加新节点不得改写旧链，对照线冻结语义不被后续回合穿透。
 */
class SnapshotLineTest {

    private fun snap(turn: Int) = TurnSnapshot(
        turn = turn,
        elapsedDays = turn,
        status = BattleStatus.ONGOING,
        winnerSide = null,
        corps = emptyList(),
        events = emptyList(),
    )

    @Test
    fun `追加保持顺序 下标读取 末份与迭代一致`() {
        var line = SnapshotLine(snap(1))
        line = line.append(snap(2)).append(snap(3))

        assertEquals(3, line.size)
        assertFalse(line.isEmpty())
        assertEquals(1, line.first().turn)
        assertEquals(3, line.lastOrNull()?.turn)
        assertEquals(2, line[1].turn)
        assertEquals(listOf(1, 2, 3), line.map { it.turn })
    }

    @Test
    fun `旧链实例不受后续追加影响`() {
        val first = SnapshotLine(snap(1))
        val second = first.append(snap(2))

        assertEquals(1, first.size)
        assertEquals(1, first.lastOrNull()?.turn)
        assertEquals(2, second.size)
        assertEquals(2, second.lastOrNull()?.turn)
    }

    @Test
    fun `reset 清掉旧链另起首份`() {
        var line = SnapshotLine(snap(1)).append(snap(2))
        line = line.reset(snap(9))

        assertEquals(1, line.size)
        assertEquals(9, line.first().turn)
        assertTrue(line.none { it.turn == 2 })
    }

    @Test
    fun `与 List 逐位相等 内容相同的链相等 哈希一致 内容不同不等`() {
        val line = SnapshotLine(snap(1)).append(snap(2)).append(snap(3))
        val same = SnapshotLine(snap(1)).append(snap(2)).append(snap(3))
        val listEquivalent = listOf(snap(1), snap(2), snap(3))
        val diff = SnapshotLine(snap(1)).append(snap(2)).append(snap(9))

        // 与 listOf(...) 双向互等，hashCode 按 List 口径一致。
        assertEquals(listEquivalent, line)
        assertEquals(line, listEquivalent)
        assertEquals(same, line)
        assertEquals(line.hashCode(), same.hashCode())
        assertEquals(listEquivalent.hashCode(), line.hashCode())

        // 内容不同不等；非 List 类型不等。null 由非空类型保证，不再写恒 false 判空断言。
        assertFalse(line == diff)
        assertNotNull(line)
        assertFalse(line.equals("not-a-list" as Any?))
    }

    @Test
    fun `下标越界抛 IndexOutOfBounds`() {
        val line = SnapshotLine(snap(1)).append(snap(2))
        try {
            line[2]
            assertFalse("下标 2 应越界", true)
        } catch (_: IndexOutOfBoundsException) {
            // 预期
        }
    }
}
