package io.legado.app.core.a2.dedupe2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * dedupe2 三件（Group / Pick / DedupeStats）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：书名作者归一建键，同键多本标 dupGroup；归一后空键
 * 判 invalid 不参与分组；组内按完整度与可信度择优，其余标 dropped 保留清单；
 * 全组同分标 tie 保留首本；统计计数与平均组内本数逐项对账。
 */
class Dedupe2Test {

    /** 正常：同书名同作者两本归为一组，两本都标 dupGroup。 */
    @Test
    fun duplicatePairLandsInDupGroup() {
        val result = Group.group(
            listOf(
                CandidateBook("a1", "红楼梦", "曹雪芹", 320_000, 80),
                CandidateBook("a2", "红楼梦", "曹雪芹", 300_000, 70),
            ),
        )
        assertEquals(1, result.dupGroups.size)
        assertEquals(2, result.dupGroups.values.first().size)
        result.dupGroups.values.first().forEach { assertTrue(it.dupGroup) }
        assertTrue(result.singletons.isEmpty())
        assertTrue(result.invalidBooks.isEmpty())
    }

    /** 正常：空格、书名号、大小写噪声归一后同键，仍判重复。 */
    @Test
    fun normalizationNoiseMergesSameKey() {
        val result = Group.group(
            listOf(
                CandidateBook("b1", "《红楼梦》", " 曹雪芹 ", 300_000, 70),
                CandidateBook("b2", "红楼梦", "曹雪芹", 280_000, 60),
            ),
        )
        assertEquals(1, result.dupGroups.size)
        assertEquals("红楼梦|曹雪芹", Group.normalize(" 红楼梦 ", " 曹雪芹 "))
    }

    /** 非法输入：书名或作者归一后为空，判 invalid 且不进任何组。 */
    @Test
    fun emptyKeyIsInvalidUngrouped() {
        val result = Group.group(
            listOf(
                CandidateBook("c1", "", "曹雪芹", 100_000, 50),
                CandidateBook("c2", "红楼梦", "  ", 100_000, 50),
                CandidateBook("c3", "《》", "鲁迅", 100_000, 50),
            ),
        )
        assertEquals(3, result.invalidBooks.size)
        result.invalidBooks.forEach {
            assertTrue(it.invalid)
            assertFalse(it.dupGroup)
        }
        assertTrue(result.dupGroups.isEmpty())
    }

    /** 正常：单本不构成重复组，进 singletons，dupGroup 为 false。 */
    @Test
    fun singletonStandsAlone() {
        val result = Group.group(
            listOf(CandidateBook("d1", "史记", "司马迁", 500_000, 90)),
        )
        assertEquals(1, result.singletons.size)
        assertFalse(result.singletons.first().dupGroup)
        assertTrue(result.dupGroups.isEmpty())
    }

    /** 正常：同组字数多的保留，其余标 dropped 但清单仍在。 */
    @Test
    fun pickKeepsLongerDropsOthersRetained() {
        val group = Pick.pickGroup(
            "史记|司马迁",
            listOf(
                CandidateBook("e1", "史记", "司马迁", 500_000, 70),
                CandidateBook("e2", "史记", "司马迁", 300_000, 70),
            ),
        )
        assertEquals("e1", group.keptBookId)
        val kept = group.picked.first { it.kept }
        val dropped = group.picked.first { it.dropped }
        assertEquals("e1", kept.book.bookId)
        assertEquals("e2", dropped.book.bookId)
        assertEquals(2, group.picked.size)
        assertFalse(group.tie)
    }

    /** 边界：全组同分标 tie，保留原始次序首本，并列本也标 tie。 */
    @Test
    fun equalScoreTieKeepsFirst() {
        val group = Pick.pickGroup(
            "论语|孔子",
            listOf(
                CandidateBook("f1", "论语", "孔子", 200_000, 80),
                CandidateBook("f2", "论语", "孔子", 200_000, 80),
            ),
        )
        assertTrue(group.tie)
        assertEquals("f1", group.keptBookId)
        group.picked.forEach { assertTrue(it.tie) }
    }

    /** 正常：字数相同时来源可信度高的优先保留。 */
    @Test
    fun pickTrustBreaksTieOnEqualWords() {
        val group = Pick.pickGroup(
            "诗经|佚名",
            listOf(
                CandidateBook("g1", "诗经", "佚名", 180_000, 50),
                CandidateBook("g2", "诗经", "佚名", 180_000, 90),
            ),
        )
        assertEquals("g2", group.keptBookId)
        assertFalse(group.tie)
    }

    /** 正常：pickAll 逐组择优，组序沿用入参次序。 */
    @Test
    fun pickAllPreservesGroupOrder() {
        val result = Pick.pickAll(
            mapOf(
                "a|甲" to listOf(
                    CandidateBook("h1", "甲", "a", 100_000, 60),
                    CandidateBook("h2", "甲", "a", 90_000, 60),
                ),
                "b|乙" to listOf(
                    CandidateBook("h3", "乙", "b", 120_000, 60),
                ),
            ),
        )
        assertEquals(2, result.groups.size)
        assertEquals("a|甲", result.groups[0].key)
        assertEquals("b|乙", result.groups[1].key)
        assertEquals(1, result.groups[0].picked.count { it.dropped })
        assertEquals(0, result.groups[1].picked.count { it.dropped })
    }

    /** 对账：分组数、淘汰数、并列数、非法数与平均组内本数逐项对账。 */
    @Test
    fun statsRecordGroupPickInvalidAndAverage() {
        val grouped = Group.group(
            listOf(
                CandidateBook("i1", "大学", "朱熹", 200_000, 80),
                CandidateBook("i2", "大学", "朱熹", 180_000, 70),
                CandidateBook("i3", "中庸", "朱熹", 160_000, 80),
                CandidateBook("i4", "礼记", "", 90_000, 60),
            ),
        )
        val picked = Pick.pickAll(
            grouped.dupGroups.mapValues { (_, members) -> members.map { it.book } },
        )
        val recorder = DedupeStatsRecorder()
        recorder.recordGroup(grouped)
        recorder.recordPick(picked)

        val stats = recorder.snapshot()
        assertEquals(1L, stats.groupCount)
        assertEquals(1L, stats.droppedCount)
        assertEquals(0L, stats.tieCount)
        assertEquals(1L, stats.invalidCount)
        assertEquals(2.0, stats.avgBooksPerGroup, 1e-9)
    }

    /** 边界：空书目输入，分组与择优回执都为空，统计基线归零不除零。 */
    @Test
    fun emptyInputBaseline() {
        val grouped = Group.group(emptyList())
        assertTrue(grouped.dupGroups.isEmpty())
        assertTrue(grouped.singletons.isEmpty())
        val picked = Pick.pickAll(emptyMap())
        assertTrue(picked.groups.isEmpty())

        val recorder = DedupeStatsRecorder()
        recorder.recordGroup(grouped)
        recorder.recordPick(picked)
        val stats = recorder.snapshot()
        assertEquals(0L, stats.groupCount)
        assertEquals(0.0, stats.avgBooksPerGroup, 1e-9)
        assertNull(Pick.pickGroup("k", emptyList()).keptBookId)
    }

    /** 边界：零字数、负字数与可信度越界不崩，评分口径钳制在合法域内。 */
    @Test
    fun dirtyWordCountAndTrustAreClamped() {
        val group = Pick.pickGroup(
            "脏数据|兜底",
            listOf(
                CandidateBook("j1", "脏数据", "兜底", 0, -30),
                CandidateBook("j2", "脏数据", "兜底", -50, 160),
            ),
        )
        assertEquals(2, group.picked.size)
        group.picked.forEach {
            assertTrue(it.score in 0.0..1.0)
        }
    }

    /** 对账：并列组计入 tie 数，平均组内本数仍按组摊。 */
    @Test
    fun statsCountTieGroup() {
        val picked = Pick.pickAll(
            mapOf(
                "x|甲" to listOf(
                    CandidateBook("k1", "甲", "x", 100_000, 70),
                    CandidateBook("k2", "甲", "x", 100_000, 70),
                ),
            ),
        )
        val recorder = DedupeStatsRecorder()
        recorder.recordPick(picked)
        val stats = recorder.snapshot()
        assertEquals(1L, stats.tieCount)
        assertEquals(1L, stats.droppedCount)
    }
}
