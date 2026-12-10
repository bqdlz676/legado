package io.legado.app.ui.rss

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [RssGroupRenamer] 与 [RssGroupRenameState] 分组重命名 / 撞名裁决 / 并入守恒纯函数单测。
 *
 * 覆盖：正常改名、名归一、撞名待裁决（两侧计数随态）、并组订阅数守恒、来源数守恒、被并组清除、
 * 不丢订阅、空名 / 纯空白拒绝、超长拒绝、组不存在拒绝、组数上限、幂等、大小写不敏感撞名、
 * 只改标签不改归属、连续改名、并组后再改名、重复并入二次拒绝；每个 sealed 分支至少一条断言。
 * 本件不跑编译，红绿只认云端 CI；断言均为可失败断言，禁 `assertTrue(true)` 式空转。
 */
class RssGroupRenamerTest {

    /** 按给定（组名, 订阅数, 来源数）三元组构造分组表。 */
    private fun groups(vararg entries: Triple<String, Int, Int>): List<RssGroup> =
        entries.map { (name, subs, sources) -> RssGroup(name, subs, sources) }

    @Test
    fun `normal rename swaps label and keeps counts`() {
        val result = RssGroupRenamer.rename(
            groups(Triple("科技", 3, 2)),
            oldName = "科技",
            newName = "前沿",
        )
        val state = result as RssGroupRenameState.Renamed
        assertEquals("科技", state.originalName)
        assertEquals("前沿", state.newName)
        val renamed = state.groups.single()
        assertEquals("前沿", renamed.name)
        assertEquals(3, renamed.subscriptionCount)
        assertEquals(2, renamed.sourceCount)
    }

    @Test
    fun `new name is trimmed and internal whitespace collapsed`() {
        val result = RssGroupRenamer.rename(
            groups(Triple("旧", 1, 1)),
            oldName = "旧",
            newName = "  人文   历史  ",
        )
        val state = result as RssGroupRenameState.Renamed
        assertEquals("人文 历史", state.newName)
        assertEquals("人文 历史", state.groups.single().name)
    }

    @Test
    fun `conflict pending carries both sides and their counts without overwrite`() {
        val result = RssGroupRenamer.rename(
            groups(Triple("旧组", 4, 3), Triple("新组", 2, 1)),
            oldName = "旧组",
            newName = "新组",
        )
        val state = result as RssGroupRenameState.ConflictPending
        assertEquals(4, state.renamingGroup.subscriptionCount)
        assertEquals(3, state.renamingGroup.sourceCount)
        assertEquals(2, state.existingGroup.subscriptionCount)
        assertEquals(1, state.existingGroup.sourceCount)
        assertEquals(2, state.retainedGroups.size)
        assertTrue(state.retainedGroups.any { it.name == "旧组" })
        assertTrue(state.retainedGroups.any { it.name == "新组" })
    }

    @Test
    fun `merge conserves subscription count as sum`() {
        val result = RssGroupRenamer.merge(
            groups(Triple("目标", 5, 2), Triple("被并", 3, 2)),
            targetName = "目标",
            absorbedName = "被并",
        )
        val state = result as RssGroupRenameState.Merged
        assertEquals(8, state.targetGroup.subscriptionCount)
        assertEquals(3, state.absorbedGroup.subscriptionCount)
    }

    @Test
    fun `merge conserves source count as sum`() {
        val result = RssGroupRenamer.merge(
            groups(Triple("目标", 5, 2), Triple("被并", 3, 4)),
            targetName = "目标",
            absorbedName = "被并",
        )
        val state = result as RssGroupRenameState.Merged
        assertEquals(6, state.targetGroup.sourceCount)
    }

    @Test
    fun `merge removes absorbed group from table`() {
        val result = RssGroupRenamer.merge(
            groups(Triple("目标", 5, 2), Triple("被并", 3, 2)),
            targetName = "目标",
            absorbedName = "被并",
        )
        val state = result as RssGroupRenameState.Merged
        assertEquals(1, state.groups.size)
        assertFalse(state.groups.any { it.name == "被并" })
        assertEquals("目标", state.groups.single().name)
    }

    @Test
    fun `merge does not lose subscriptions moved into target`() {
        val result = RssGroupRenamer.merge(
            groups(Triple("甲", 2, 1), Triple("乙", 6, 3)),
            targetName = "甲",
            absorbedName = "乙",
        )
        val state = result as RssGroupRenameState.Merged
        val target = state.groups.single()
        assertEquals(8, target.subscriptionCount)
        assertEquals(4, target.sourceCount)
    }

    @Test
    fun `blank new name is rejected`() {
        val result = RssGroupRenamer.rename(
            groups(Triple("甲", 1, 1)),
            oldName = "甲",
            newName = "",
        )
        val state = result as RssGroupRenameState.RejectedBlank
        assertEquals("甲", state.retainedGroups.single().name)
        assertTrue(state.reason.isNotEmpty())
    }

    @Test
    fun `whitespace only new name is rejected`() {
        val result = RssGroupRenamer.rename(
            groups(Triple("甲", 1, 1)),
            oldName = "甲",
            newName = "   \t  ",
        )
        assertTrue(result is RssGroupRenameState.RejectedBlank)
        assertEquals(1, (result as RssGroupRenameState.RejectedBlank).retainedGroups.size)
    }

    @Test
    fun `name over max length is rejected`() {
        val longName = "a".repeat(RenameLimits.MAX_NAME_LENGTH + 1)
        val result = RssGroupRenamer.rename(
            groups(Triple("甲", 1, 1)),
            oldName = "甲",
            newName = longName,
        )
        val state = result as RssGroupRenameState.RejectedTooLong
        assertEquals(1, state.retainedGroups.size)
        assertEquals(RenameLimits.MAX_NAME_LENGTH + 1, longName.length)
    }

    @Test
    fun `unknown source group is rejected on rename`() {
        val result = RssGroupRenamer.rename(
            groups(Triple("甲", 1, 1)),
            oldName = "不存在",
            newName = "新名",
        )
        val state = result as RssGroupRenameState.RejectedUnknown
        assertEquals("甲", state.retainedGroups.single().name)
    }

    @Test
    fun `unknown absorbed group is rejected on merge`() {
        val result = RssGroupRenamer.merge(
            groups(Triple("甲", 1, 1)),
            targetName = "甲",
            absorbedName = "幽灵",
        )
        assertTrue(result is RssGroupRenameState.RejectedUnknown)
    }

    @Test
    fun `group limit rejects introducing a fresh label at cap`() {
        val capped = (0 until RenameLimits.MAX_GROUP_COUNT)
            .map { RssGroup("g$it", subscriptionCount = 1, sourceCount = 1) }
        val result = RssGroupRenamer.rename(
            capped,
            oldName = "g0",
            newName = "全新分组",
        )
        val state = result as RssGroupRenameState.RejectedGroupLimit
        assertEquals(RenameLimits.MAX_GROUP_COUNT, state.retainedGroups.size)
    }

    @Test
    fun `rename to same normalized label is idempotent`() {
        val first = RssGroupRenamer.rename(
            groups(Triple("  甲  ", 2, 1)),
            oldName = "甲",
            newName = "甲",
        )
        val second = RssGroupRenamer.rename(
            (first as RssGroupRenameState.Renamed).groups,
            oldName = "甲",
            newName = "  甲 ",
        )
        val state = second as RssGroupRenameState.Renamed
        assertEquals("甲", state.newName)
        assertEquals(2, state.groups.single().subscriptionCount)
    }

    @Test
    fun `case insensitive name collision lands pending not overwrite`() {
        val result = RssGroupRenamer.rename(
            groups(Triple("旧组", 1, 1), Triple("News", 2, 2)),
            oldName = "旧组",
            newName = "news",
        )
        val state = result as RssGroupRenameState.ConflictPending
        assertEquals("News", state.existingGroup.name)
        assertEquals(2, state.existingGroup.subscriptionCount)
    }

    @Test
    fun `rename only relabels and does not move ownership counts`() {
        val before = groups(Triple("甲", 7, 4), Triple("乙", 3, 2))
        val result = RssGroupRenamer.rename(before, oldName = "甲", newName = "丙")
        val state = result as RssGroupRenameState.Renamed
        val kept = state.groups.first { it.name == "乙" }
        assertEquals(3, kept.subscriptionCount)
        assertEquals(2, kept.sourceCount)
        val renamed = state.groups.first { it.name == "丙" }
        assertEquals(7, renamed.subscriptionCount)
        assertEquals(4, renamed.sourceCount)
    }

    @Test
    fun `consecutive renames chain labels A to B to C`() {
        var current: List<RssGroup> = groups(Triple("甲", 3, 1))
        val first = RssGroupRenamer.rename(current, oldName = "甲", newName = "乙")
        current = (first as RssGroupRenameState.Renamed).groups
        val second = RssGroupRenamer.rename(current, oldName = "乙", newName = "丙")
        val state = second as RssGroupRenameState.Renamed
        assertEquals("丙", state.newName)
        assertEquals(3, state.groups.single().subscriptionCount)
    }

    @Test
    fun `merged group can be renamed afterwards`() {
        val merged = RssGroupRenamer.merge(
            groups(Triple("甲", 4, 2), Triple("乙", 2, 1)),
            targetName = "甲",
            absorbedName = "乙",
        )
        val mergedGroups = (merged as RssGroupRenameState.Merged).groups
        val renamed = RssGroupRenamer.rename(mergedGroups, oldName = "甲", newName = "合集")
        val state = renamed as RssGroupRenameState.Renamed
        assertEquals("合集", state.newName)
        assertEquals(6, state.groups.single().subscriptionCount)
        assertEquals(3, state.groups.single().sourceCount)
    }

    @Test
    fun `repeated merge second pass rejects absorbed unknown`() {
        val once = RssGroupRenamer.merge(
            groups(Triple("甲", 4, 2), Triple("乙", 2, 1)),
            targetName = "甲",
            absorbedName = "乙",
        )
        val twice = RssGroupRenamer.merge(
            (once as RssGroupRenameState.Merged).groups,
            targetName = "甲",
            absorbedName = "乙",
        )
        assertTrue(twice is RssGroupRenameState.RejectedUnknown)
    }
}
